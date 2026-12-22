"""Check the authenticated claim endpoint in the isolated Compose project."""
import json
import subprocess
import sys
import urllib.error
import urllib.request

base, project = sys.argv[1:]
assert project.startswith('coupon-check-')
activity = '00000000-0000-0000-0000-000000000004'


def run(service, *args):
    return subprocess.check_output(['docker', 'compose', '-p', project, '-f', 'compose.yml',
                                    'exec', '-T', service, *args], text=True).strip()


def post(path, expected, body=None, **headers):
    request = urllib.request.Request(base + path, method='POST',
                                     data=json.dumps(body).encode() if body is not None else b'',
                                     headers={'Content-Type': 'application/json', **headers})
    try:
        response = urllib.request.urlopen(request, timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        assert response.status == expected, (path, response.status, expected)
        payload = response.read()
        return response.headers, json.loads(payload) if payload else None


def login(email):
    _, body = post('/api/auth/login', 200, dict(email=email, password='demo-test-passphrase'))
    return 'Bearer ' + body['accessToken']


run('db', 'psql', '-U', 'coupon', '-d', 'coupon', '-v', 'ON_ERROR_STOP=1', '-c', f"""
    INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
    VALUES ('{activity}', 'one coupon', 1, 1, now()-interval '1 day', now()+interval '1 day', 100)
""")
route = f'/api/activities/{activity}/claims'
post(route, 401, **{'Idempotency-Key': 'first'})
auth = {'Authorization': login('a@example.org')}
post(route, 400, **auth)
first = {**auth, 'Idempotency-Key': 'first'}
_, accepted = post(route, 202, **first)
assert accepted['status'] == 'QUEUED' and accepted['eventId']
assert post(route, 202, **first)[1] == accepted
assert post(route, 409, **auth, **{'Idempotency-Key': 'other'})[1]['status'] == 'ALREADY_CLAIMED'
for _ in range(2):
    assert post(route, 202, **first)[1] == accepted
headers, body = post(route, 429, **first)
assert body['status'] == 'RATE_LIMITED' and int(headers['Retry-After']) >= 1
assert post(route, 409, Authorization=login('b@example.org'),
            **{'Idempotency-Key': 'first'})[1]['status'] == 'SOLD_OUT'
assert run('redis', 'redis-cli', 'XLEN', f'coupon:{{{activity}}}:events') == '1'
print('Claim API checks passed')

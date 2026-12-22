"""在隔離的 Compose 環境驗證登入後的領券 API。"""
import json
import subprocess
import sys
import time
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

# 發券查詢經過同一套 JWT 驗證，只回傳目前登入帳號的紀錄。
def issued(activity_id, authorization, event_id):
    path = f'/api/activities/{activity_id}/claims/me'
    for _ in range(75):
        req = urllib.request.Request(base + path, headers={'Authorization': authorization})
        with urllib.request.urlopen(req, timeout=5) as response:
            result = json.load(response)
        if result == {'status': 'ISSUED', 'eventId': event_id}:
            return
        assert result == {'status': 'QUEUED', 'eventId': event_id}, result
        time.sleep(1)
    raise AssertionError('Timed out waiting for issuance')


def database_stock(activity_id):
    return run('db', 'psql', '-U', 'coupon', '-d', 'coupon', '-Atc', f"""
        SELECT remaining, (SELECT count(*) FROM coupon.issued_coupon WHERE activity_id = a.id)
        FROM coupon.coupon_activity a WHERE id = '{activity_id}'
    """)


issued(activity, auth['Authorization'], accepted['eventId'])
assert database_stock(activity) == '0|1'

# 模擬轉送已成功但 Stream 尚未記住進度，重送同一事件。
key = f'coupon:{{{activity}}}:events'
assert run('redis', 'redis-cli', 'XGROUP', 'SETID', key, 'coupon-relay', '0-0') == 'OK'
for _ in range(25):
    group = json.loads(run('redis', 'redis-cli', '--json', 'XINFO', 'GROUPS', key))[0]
    group = dict(zip(group[::2], group[1::2])) if isinstance(group, list) else group
    if group['last-delivered-id'] == accepted['eventId'] and group['pending'] == 0:
        queues = json.loads(run('rabbitmq', 'rabbitmqctl', '-q', 'list_queues',
                                'name', 'messages_ready', 'messages_unacknowledged', '--formatter=json'))
        by_name = {queue['name']: queue for queue in queues}
        issue_queue = by_name['coupon.issue']
        dead_queue = by_name['coupon.issue.dead']
        assert dead_queue['messages_ready'] == 0 and dead_queue['messages_unacknowledged'] == 0
        if issue_queue['messages_ready'] == 0 and issue_queue['messages_unacknowledged'] == 0:
            break
    time.sleep(1)
else:
    raise AssertionError('Duplicate event was not forwarded')
assert database_stock(activity) == '0|1'

# Broker 中斷時仍可預扣。轉送未確認的事件留在 Redis，恢復後發券。
second = '00000000-0000-0000-0000-000000000005'
run('db', 'psql', '-U', 'coupon', '-d', 'coupon', '-v', 'ON_ERROR_STOP=1', '-c', f"""
    INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
    VALUES ('{second}', 'broker outage', 1, 1, now()-interval '1 day', now()+interval '1 day', 100)
""")
command = ['docker', 'compose', '-p', project, '-f', 'compose.yml']
subprocess.run(command + ['stop', 'rabbitmq'], check=True)
try:
    _, queued = post(f'/api/activities/{second}/claims', 202, **first)
    second_key = f'coupon:{{{second}}}:events'
    for _ in range(15):
        try:
            pending = json.loads(run('redis', 'redis-cli', '--json', 'XPENDING', second_key, 'coupon-relay'))
            if isinstance(pending, list) and pending[0] == 1:
                break
        except (ValueError, subprocess.CalledProcessError):
            pass
        time.sleep(1)
    else:
        raise AssertionError('Claim did not enter pending Stream state')
    assert database_stock(second) == '1|0'
finally:
    subprocess.run(command + ['start', 'rabbitmq'], check=True)
issued(second, auth['Authorization'], queued['eventId'])
assert database_stock(second) == '0|1'
audit = json.loads(subprocess.check_output([sys.executable, "scripts/reconcile-activity.py", second, "--project", project]))
assert audit["result"] == "COUNTS_MATCH" and audit["reservedNotYetIssued"] == 0
print('Issuance, duplicate forwarding, and broker recovery checks passed')

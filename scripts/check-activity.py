"""Verify authenticated activity reads against the isolated Compose project."""
import concurrent.futures
import json
import subprocess
import sys
import urllib.error
import urllib.request

base, project, stage = sys.argv[1:]
assert project.startswith('coupon-check-')
ids = ['00000000-0000-0000-0000-00000000000' + str(i) for i in (1, 2, 3)]
path = '/api/activities'


def run(service, *args):
    return subprocess.check_output(['docker', 'compose', '-p', project, '-f', 'compose.yml',
                                    'exec', '-T', service, *args], text=True).strip()


def stock(index, action, *values):
    return run('redis', 'redis-cli', action, 'coupon:{' + ids[index] + '}:stock', *values)


def get(route, status=200, authenticated=True):
    headers = {'Authorization': 'Bearer ' + token} if authenticated else {}
    try:
        with urllib.request.urlopen(urllib.request.Request(base + route, headers=headers), timeout=10) as r:
            assert r.status == status
            return json.load(r)
    except urllib.error.HTTPError as error:
        assert error.code == status, (route, error.code, status)


get(path, 401, False)
get(path + '/' + ids[0], 401, False)
login = urllib.request.Request(base + '/api/auth/login',
    data=json.dumps(dict(email='a@example.org', password='demo-test-passphrase')).encode(),
    headers={'Content-Type': 'application/json'})
with urllib.request.urlopen(login, timeout=10) as response:
    token = json.load(response)['accessToken']

if stage == 'initial':
    run('db', 'psql', '-U', 'coupon', '-d', 'coupon', '-v', 'ON_ERROR_STOP=1', '-c', f"""
        INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
        VALUES ('{ids[0]}','active',10,10,now()-interval '1 day',now()+interval '1 day',100),
               ('{ids[1]}','future',20,20,now()+interval '1 day',now()+interval '2 days',200),
               ('{ids[2]}','past',30,30,now()-interval '2 days',now()-interval '1 day',300)
    """)
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        views = list(pool.map(lambda _: get(path + '/' + ids[0]), range(4)))
    assert all(v['remaining'] == 10 and v['period'] == 'ACTIVE' for v in views)
    assert stock(0, 'DECRBY', '3') == '7'
    assert get(path + '/' + ids[0])['remaining'] == 7
    items = get(path)
    assert [i['period'] for i in items] == ['ENDED', 'ACTIVE', 'UPCOMING']
    assert items[1]['faceValueTwd'] == 100
    get(path + '?page=-1', 400)
    get(path + '/00000000-0000-0000-0000-000000000099', 404)
    assert stock(2, 'DECRBY', '30') == '0'
    sold_out = get(path + '/' + ids[2])
    assert sold_out['stockKnown'] and sold_out['remaining'] == 0
    assert stock(2, 'DEL') == '1'
    assert stock(2, 'LPUSH', 'wrong-type') == '1'
    assert stock(0, 'DEL') == '1'
    assert get(path + '/' + ids[0])['remaining'] is None
    assert stock(0, 'EXISTS') == '0'
    assert stock(0, 'SET', '10') == 'OK'
    assert stock(1, 'DECRBY', '5') == '15'

items = {item['id']: item for item in get(path)}
assert items[ids[0]]['remaining'] is None and not items[ids[0]]['stockKnown']
assert items[ids[1]]['remaining'] == 15
assert not items[ids[2]]['stockKnown']
print('Activity checks passed:', stage)

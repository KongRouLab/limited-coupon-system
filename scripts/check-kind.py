"""驗證專用 kind 環境的兩個 Pod 共用領券狀態。"""
import concurrent.futures
import contextlib
import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.request
import uuid

cluster = 'kind-coupon-phase9'
kubeconfig = os.environ['COUPON_KUBECONFIG']
command = ['kubectl', '--kubeconfig', kubeconfig, '--context', cluster, '-n', 'coupon']


def kube(*args):
    return subprocess.check_output(command + list(args), text=True).strip()


@contextlib.contextmanager
def forward(resource):
    with subprocess.Popen(command + ['port-forward', resource, ':8080'],
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True) as process:
        try:
            for line in process.stdout:
                match = re.search(r'Forwarding from 127\.0\.0\.1:(\d+)', line)
                if match:
                    yield f'http://127.0.0.1:{match[1]}'
                    return
            raise RuntimeError(f'無法開啟 {resource} 的 port-forward')
        finally:
            process.terminate()


def request(base, path, expected=200, data=None, headers=None):
    req = urllib.request.Request(base + path, data=data, headers=headers or {})
    try:
        response = urllib.request.urlopen(req, timeout=10)
    except urllib.error.HTTPError as failure:
        response = failure
    with response:
        assert response.status == expected, (path, response.status, expected)
        return response.read()


def db(sql):
    return kube('exec', 'statefulset/db', '--', 'psql', '-U', 'coupon', '-d', 'coupon',
                '-v', 'ON_ERROR_STOP=1', '-Atqc', sql)


assert subprocess.check_output(['kubectl', '--kubeconfig', kubeconfig, 'config', 'current-context'],
                               text=True).strip() == cluster
pods = json.loads(kube('get', 'pod', '-l', 'app=backend', '-o', 'json'))['items']
ready = [pod['metadata']['name'] for pod in pods if not pod['metadata'].get('deletionTimestamp') and
         any(c['type'] == 'Ready' and c['status'] == 'True' for c in pod['status'].get('conditions', []))]
assert len(ready) == 2, ready
activity = str(uuid.uuid4())
db(f"""
INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
VALUES ('{activity}', 'kind smoke test', 1, 1, now()-interval '1 minute', now()+interval '1 hour', 100)
""")

with contextlib.ExitStack() as stack:
    web = stack.enter_context(forward('service/web'))
    backends = [stack.enter_context(forward(f'pod/{pod}')) for pod in ready]
    assert '限量優惠券' in request(web, '/').decode()
    assert json.loads(request(web, '/api/ready')) is True
    credentials = json.dumps(dict(email=f'{activity}@kind.example.test',
                                  password='isolated-kind-test-only')).encode()
    headers = {'Content-Type': 'application/json'}
    request(web, '/api/auth/register', 201, credentials, headers)
    login = json.loads(request(web, '/api/auth/login', 200, credentials, headers))
    auth = {'Authorization': f"Bearer {login['accessToken']}", 'Idempotency-Key': activity}
    route = f'/api/activities/{activity}/claims'

    def claim(base):
        return json.loads(request(base, route, 202, b'', auth))

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as workers:
        first, second = workers.map(claim, backends)
    assert first == second and first['status'] == 'QUEUED' and first['eventId']

    for _ in range(40):
        status = json.loads(request(web, route + '/me', headers=auth))
        if status == {'status': 'ISSUED', 'eventId': first['eventId']}:
            break
        time.sleep(1)
    else:
        raise AssertionError('等待正式發券逾時')

    listing = json.loads(request(web, '/api/coupons/me', headers=auth))
    coupon, = listing['items']
    assert coupon['activityId'] == activity and coupon['status'] == 'UNUSED'
    order = json.dumps(dict(items=[dict(sku='notebook', quantity=1)], couponId=coupon['id'])).encode()
    result = json.loads(request(web, '/api/orders', 201, order, {
        **headers, **auth, 'Idempotency-Key': str(uuid.uuid4()),
    }))
    assert (result['subtotalTwd'], result['discountTwd'], result['totalTwd']) == (80, 80, 0)
    listing = json.loads(request(web, '/api/coupons/me', headers=auth))
    redeemed, = listing['items']
    assert redeemed['id'] == coupon['id'] and redeemed['status'] == 'USED'

assert db(f"""
SELECT remaining, (SELECT count(*) FROM coupon.issued_coupon WHERE activity_id = a.id)
FROM coupon.coupon_activity a WHERE id = '{activity}'
""") == '0|1'
assert kube('exec', 'statefulset/redis', '--', 'redis-cli', 'GET',
            f'coupon:{{{activity}}}:stock') == '0'
assert kube('exec', 'statefulset/redis', '--', 'redis-cli', 'XLEN',
            f'coupon:{{{activity}}}:events') == '1'
print('kind 雙 Pod 回傳同一事件，正式發券 1 張，PostgreSQL 與 Redis 餘量均為 0，結帳折抵至 0 元')

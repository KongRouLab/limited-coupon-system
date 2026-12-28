"""在隔離 Compose 環境驗證商品價格、結帳和票券核銷。"""
import concurrent.futures
import json
import subprocess
import sys
import urllib.error
import urllib.request
import uuid

base, project = sys.argv[1:]
assert project.startswith('coupon-check-')


def request(path, expected=None, authorization=None, body=None, key=None, method=None):
    headers = {'Content-Type': 'application/json'}
    if authorization:
        headers['Authorization'] = authorization
    if key:
        headers['Idempotency-Key'] = key
    data = json.dumps(body).encode() if body is not None else None
    try:
        response = urllib.request.urlopen(urllib.request.Request(base + path, data, headers, method=method), timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        status = response.status
        payload = response.read()
    if expected is not None:
        assert status == expected, (path, status, expected, payload)
    return status, json.loads(payload) if payload and payload[:1] in (b'{', b'[', b'"') else None


def login(email):
    _, result = request('/api/auth/login', 200, body=dict(email=email, password='demo-test-passphrase'))
    return 'Bearer ' + result['accessToken']


def sql(query):
    return subprocess.check_output(['docker', 'compose', '-p', project, '-f', 'compose.yml',
                                    'exec', '-T', 'db', 'psql', '-q', '-U', 'coupon', '-d', 'coupon',
                                    '-v', 'ON_ERROR_STOP=1', '-Atc', query], text=True).strip()


def make_coupon():
    coupon_id = uuid.uuid4()
    activity_id = uuid.uuid4()
    sql(f"""
        INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
        VALUES ('{activity_id}', 'checkout fixture', 1, 0, now()-interval '2 days',
                now()-interval '1 day', 150);
        INSERT INTO coupon.issued_coupon(id, activity_id, account_id, stream_event_id, issued_at, expires_at)
        SELECT '{coupon_id}', '{activity_id}', id, '100-0', now(), now()+interval '168 hours'
        FROM coupon.account WHERE email='a@example.org';
    """)
    return str(coupon_id)


def buy(authorization, coupon_id, key, expected=None, quantity=1):
    return request('/api/orders', expected, authorization, key=key,
                   body=dict(items=[dict(sku='notebook', quantity=quantity)], couponId=coupon_id))


a, b = login('a@example.org'), login('b@example.org')
_, catalog = request('/api/products', 200, a)
assert any(item['sku'] == 'notebook' and item['unitPriceTwd'] == 80 for item in catalog['items'])

coupon = make_coupon()
buy(b, coupon, str(uuid.uuid4()), 404)
keys = [str(uuid.uuid4()), str(uuid.uuid4())]
with concurrent.futures.ThreadPoolExecutor(2) as pool:
    results = list(pool.map(lambda key: buy(a, coupon, key), keys))
assert sorted(status for status, _ in results) == [201, 409]
winner = next(i for i, (status, _) in enumerate(results) if status == 201)
ordered = results[winner][1]
assert ordered['subtotalTwd'] == 80 and ordered['discountTwd'] == 80 and ordered['totalTwd'] == 0
replayed = buy(a, coupon, keys[winner], 200)[1]
assert replayed == ordered, (ordered, replayed)
buy(a, coupon, keys[winner], 409, quantity=2)
assert sql(f"SELECT status FROM coupon.issued_coupon WHERE id='{coupon}'") == 'USED'
assert sql(f"SELECT count(*) FROM coupon.purchase_order WHERE coupon_id='{coupon}'") == '1'

# 在隔離資料庫強制建單失敗，核對同一筆交易內的券狀態也回滾。
coupon = make_coupon()
fail_key = str(uuid.uuid4())
sql(f"""
    CREATE FUNCTION coupon.test_order_failure() RETURNS trigger LANGUAGE plpgsql AS $$
    BEGIN
        IF NEW.request_id = '{fail_key}' THEN RAISE EXCEPTION 'test order failure'; END IF;
        RETURN NEW;
    END $$;
    CREATE TRIGGER test_order_failure BEFORE INSERT ON coupon.purchase_order
    FOR EACH ROW EXECUTE FUNCTION coupon.test_order_failure();
""")
try:
    buy(a, coupon, fail_key, 500)
    assert sql(f"SELECT status FROM coupon.issued_coupon WHERE id='{coupon}'") == 'UNUSED'
    assert sql(f"SELECT count(*) FROM coupon.purchase_order WHERE request_id='{fail_key}'") == '0'
finally:
    sql("DROP TRIGGER test_order_failure ON coupon.purchase_order; DROP FUNCTION coupon.test_order_failure();")
buy(a, coupon, fail_key, 201)
print('Checkout pricing, concurrent redemption, retry, and rollback checks passed')

# 單一 JWT 在授權與撤權後應立即反映資料庫角色。
products = '/api/admin/products'
activities = '/api/admin/activities'
request(products, 401)
request(products, 403, b)
sql("UPDATE coupon.account SET role='ADMIN' WHERE email='b@example.org'")
assert request('/api/me', 200, b)[1]['role'] == 'ADMIN'
item = dict(sku='demo11', name='tea11', unitPriceTwd=50)
request(products, 201, b, item)
request(products, 409, b, item)
assert request(products + '?q=tea11&listed=false', 200, b)[1]['items'][0]['sku'] == 'demo11'
assert all(p['sku'] != 'demo11' for p in request('/api/products', 200, a)[1]['items'])
change = dict(name='updated', unitPriceTwd=60, listed=True, version=0)
request(products + '/demo11', 200, b, change, method='PUT')
request(products + '/demo11', 409, b, change, method='PUT')
cart = dict(items=[dict(sku='demo11', quantity=1, expectedUnitPriceTwd=50)], couponId=make_coupon())
assert request('/api/orders', 409, a, cart, str(uuid.uuid4()))[1]['code'] == 'CATALOG_CHANGED'
assert sql(f"SELECT status FROM coupon.issued_coupon WHERE id='{cart['couponId']}'") == 'UNUSED'
cart['items'][0]['expectedUnitPriceTwd'] = 60
order_key = str(uuid.uuid4())
receipt = request('/api/orders', 201, a, cart, order_key)[1]
request(products + '/demo11', 200, b, dict(change, listed=False, version=1, unitPriceTwd=80), method='PUT')
assert request('/api/orders', 200, a, cart, order_key)[1] == receipt
cart['couponId'] = make_coupon()
cart['items'][0]['expectedUnitPriceTwd'] = 80
request('/api/orders', 409, a, cart, str(uuid.uuid4()))
assert sql(f"SELECT status FROM coupon.issued_coupon WHERE id='{cart['couponId']}'") == 'UNUSED'

draft = dict(title='Phase 11', total=3, faceValueTwd=40, startsAt='2020-01-01T00:00:00Z',
             endsAt='2099-01-01T00:00:00Z', version=0)
request(activities, 403, a, draft)
activity_id = request(activities, 201, b, draft)[1]
path = activities + '/' + activity_id
public = '/api/activities/' + activity_id
request(public, 404, a)
request(public + '/claims', 404, a, {}, str(uuid.uuid4()))
assert all(row['id'] != activity_id for row in request('/api/activities', 200, a)[1])
request(path, 200, b, dict(draft, total=4), method='PUT')
request(path + '/publish?version=0', 409, b, {})
publish = path + '/publish?version=1'
with concurrent.futures.ThreadPoolExecutor(2) as pool:
    list(pool.map(lambda _: request(publish, 200, b, {}), range(2)))
request(path, 409, b, draft, method='PUT')
assert request(public, 200, b)[1]['remaining'] == 4
request(public + '/claims', 403, b, {}, str(uuid.uuid4()))
request(public + '/claims/me', 403, b)
request('/api/coupons/me', 403, b)
buy(b, None, str(uuid.uuid4()), 403)
assert request(public, 200, b)[1]['remaining'] == 4
request(public + '/claims', 202, a, {}, str(uuid.uuid4()))
request(publish, 200, b, {})
assert request(public, 200, a)[1]['remaining'] == 3
page = 0
while True:
    result = request(activities + f'?page={page}', 200, b)[1]
    match = next((row for row in result['items'] if row['id'] == activity_id), None)
    if match:
        assert match['remaining'] == 3
        break
    assert result['hasNext'], 'Published activity missing from admin pages'
    page += 1
actions = request('/api/admin/actions', 200, b)[1]['items']
assert sum(row['action'] == 'PUBLISH_ACTIVITY' for row in actions) == 1
sql("UPDATE coupon.account SET role='MEMBER' WHERE email='b@example.org'")
request(products, 403, b)
request('/api/coupons/me', 200, b)
request(public + '/claims', 202, b, {}, str(uuid.uuid4()))
buy(b, None, str(uuid.uuid4()), 201)
print('Phase 11 administrative checks passed')

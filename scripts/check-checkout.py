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


def request(path, expected=None, authorization=None, body=None, key=None):
    headers = {'Content-Type': 'application/json'}
    if authorization:
        headers['Authorization'] = authorization
    if key:
        headers['Idempotency-Key'] = key
    data = json.dumps(body).encode() if body is not None else None
    try:
        response = urllib.request.urlopen(urllib.request.Request(base + path, data, headers), timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        status = response.status
        payload = response.read()
    if expected is not None:
        assert status == expected, (path, status, expected, payload)
    return status, json.loads(payload) if payload else None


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

"""在隔離的 Compose 環境驗證本人票券查詢與到期排程。"""
from datetime import datetime, timedelta
import json
from pathlib import Path
import subprocess
import sys
import time
import urllib.error
import urllib.request

base, project = sys.argv[1:]
assert project.startswith('coupon-check-')
activity_ids = {'00000000-0000-0000-0000-000000000004',
                '00000000-0000-0000-0000-000000000005'}


def request(path, authorization=None, email=None):
    headers = {'Content-Type': 'application/json'}
    if authorization:
        headers['Authorization'] = authorization
    body = json.dumps(dict(email=email, password='demo-test-passphrase')).encode() if email else None
    try:
        response = urllib.request.urlopen(urllib.request.Request(base + path, body, headers), timeout=10)
    except urllib.error.HTTPError as error:
        return error.code, None
    with response:
        return response.status, json.load(response)


def login(email):
    status, body = request('/api/auth/login', email=email)
    assert status == 200
    return 'Bearer ' + body['accessToken']


def psql(sql):
    return subprocess.check_output(['docker', 'compose', '-p', project, '-f', 'compose.yml',
                                    'exec', '-T', 'db', 'psql', '-U', 'coupon', '-d', 'coupon',
                                    '-v', 'ON_ERROR_STOP=1', '-Atc', sql], text=True).strip()


# 在交易內建立 V4 形狀的資料表，執行同一份 V5 回填後回滾測試資料。
migration = Path('backend/src/main/resources/db/migration/V5__issued_coupon_expiration.sql').read_text()
migration = migration.replace('coupon.issued_coupon', 'pg_temp.issued_coupon')
backfill = psql("""
    BEGIN;
    CREATE TEMP TABLE issued_coupon (id integer, account_id uuid, issued_at timestamptz);
    INSERT INTO issued_coupon VALUES (1, gen_random_uuid(), now()-interval '8 days'),
                                     (2, gen_random_uuid(), now()-interval '1 day');
""" + migration + """
    SELECT status, extract(epoch FROM expires_at - issued_at)::bigint FROM issued_coupon ORDER BY id;
    ROLLBACK;
""")
assert 'EXPIRED|604800' in backfill and 'UNUSED|604800' in backfill

route = '/api/coupons/me'
assert request(route)[0] == 401
a, b = login('a@example.org'), login('b@example.org')
assert request(route + '?page=-1', a)[0] == 400
assert request(route, b) == (200, dict(items=[], page=0, hasNext=False))
status, listing = request(route, a)
assert status == 200 and not listing['hasNext'], (status, listing)
assert {item['activityId'] for item in listing['items']} == activity_ids
assert all(item['status'] == 'UNUSED' and item['expiresAt'] for item in listing['items'])
for item in listing['items']:
    issued = datetime.fromisoformat(item['issuedAt'].replace('Z', '+00:00'))
    expiry = datetime.fromisoformat(item['expiresAt'].replace('Z', '+00:00'))
    assert expiry - issued == timedelta(days=7)
unused, used = sorted(activity_ids)

# 直接設定測試資料，驗證排程不覆寫已核銷的券。
psql(f"""
    UPDATE coupon.issued_coupon
    SET issued_at = now() - interval '30 days', expires_at = now() - interval '1 day',
        status = CASE WHEN activity_id = '{used}' THEN 'USED' ELSE 'UNUSED' END
    WHERE activity_id IN ('{unused}', '{used}')
""")
for _ in range(25):
    if psql(f"SELECT status FROM coupon.issued_coupon WHERE activity_id = '{unused}'") == 'EXPIRED':
        break
    time.sleep(1)
else:
    raise AssertionError('Expiration scheduler did not persist EXPIRED')
time.sleep(2)  # 再經過至少一次整合測試排程。
status, listing = request(route, a)
assert status == 200
assert {item['activityId']: item['status'] for item in listing['items']} == {unused: 'EXPIRED', used: 'USED'}
assert psql(f"SELECT status FROM coupon.issued_coupon WHERE activity_id = '{used}'") == 'USED'
# 用隔離的固定資料驗證第二頁，以及相同發券時間下的 UUID 排序。
psql("""
    WITH inserted AS (
        INSERT INTO coupon.coupon_activity (id,title,total,remaining,starts_at,ends_at,face_value_twd)
        SELECT gen_random_uuid(), 'pagination ' || i, 1, 0, now()-interval '1 day',
               now()+interval '1 day', 100
        FROM generate_series(1,21) AS i RETURNING id
    )
    INSERT INTO coupon.issued_coupon (id,activity_id,account_id,stream_event_id,issued_at,expires_at)
    SELECT gen_random_uuid(), inserted.id, account.id, '1-0', now(), now()+interval '168 hours'
    FROM inserted CROSS JOIN coupon.account account WHERE account.email = 'b@example.org'
""")
status, first = request(route, b)
assert status == 200 and first['hasNext'] and len(first['items']) == 20
status, second = request(route + '?page=1', b)
assert status == 200 and not second['hasNext'] and len(second['items']) == 1
ids = [item['id'] for item in first['items'] + second['items']]
assert len(set(ids)) == 21 and ids == sorted(ids, reverse=True)
assert {item['activityId'] for item in request(route, a)[1]['items']} == activity_ids
print('My coupons, account isolation, pagination, and expiration checks passed')

"""使用隔離的 Compose 資料庫驗證身分驗證 API。"""
import concurrent.futures
import json
import sys
import uuid
import urllib.error
import urllib.request
from http.cookies import SimpleCookie

base = sys.argv[1] + '/api/'


def request(path, body=None, access=None, cookie=None, header=True):
    headers = {'Content-Type': 'application/json'}
    if header:
        headers['X-Coupon-Request'] = '1'
    if access:
        headers['Authorization'] = 'Bearer ' + access
    if cookie:
        headers['Cookie'] = 'refresh=' + cookie
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data, headers=headers)
    try:
        response = urllib.request.urlopen(req, timeout=10)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        return response.status, response.headers, response.read()


def check(code, *args, **kwargs):
    status, headers, body = request(*args, **kwargs)
    assert status == code, (args[0], status, code)
    assert str(uuid.UUID(headers["X-Request-Id"])) == headers["X-Request-Id"]
    return headers, body


def session(headers, body):
    c = SimpleCookie(headers['Set-Cookie'])['refresh']
    assert c['httponly'] and c['samesite'] == 'Strict' and c['max-age'] == '604800'
    data = json.loads(body)
    assert data['expiresIn'] == 900 and set(data) == {'accessToken', 'expiresIn'}
    return data['accessToken'], c.value


def identity(access):
    return json.loads(check(200, 'me', access=access)[1])['id']


check(401, 'me')
check(401, 'auth/refresh', {})
check(400, "auth/register", dict(email="a@example.org", password="short"))
ids = []
for name in ['a', 'b']:
    credentials = dict(email=name + '@example.org', password='demo-test-passphrase')
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        signups = list(pool.map(lambda _: request('auth/register', credentials), range(2)))
    assert sorted(r[0] for r in signups) == [201, 409]
    check(409, 'auth/register', dict(credentials, email=credentials['email'].upper()))
    check(401, 'auth/login', dict(credentials, password='incorrect password'))
    access, refresh = session(*check(200, 'auth/login', credentials))
    ids.append(identity(access))
    _, other_device = session(*check(200, 'auth/login', credentials))
    check(401, 'me', access=access + 'invalid')
    assert request('auth/refresh', {}, cookie=refresh, header=False)[0] in (400, 401, 403, 404)
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda _: request('auth/refresh', {}, cookie=refresh), range(2)))
    assert sorted(r[0] for r in results) == [200, 401]
    access2, refresh2 = session(*next(r[1:] for r in results if r[0] == 200))
    assert refresh2 != refresh and identity(access2) == ids[-1]
    check(401, 'auth/refresh', {}, cookie=refresh)
    headers, _ = check(204, 'auth/logout', {}, cookie=refresh if name == 'a' else refresh2)
    assert 'Max-Age=0' in headers['Set-Cookie']
    check(401, 'auth/refresh', {}, cookie=refresh2)
    assert identity(access2) == ids[-1]
    # 登出只應撤銷這次登入，另一台裝置應能繼續續期。
    other_access, other_refresh = session(*check(200, 'auth/refresh', {}, cookie=other_device))
    assert identity(other_access) == ids[-1]
    check(204, 'auth/logout', {}, cookie=other_refresh)
assert ids[0] != ids[1]
print('Authentication and concurrent rotation passed')

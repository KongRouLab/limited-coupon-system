"""只在隔離 Compose 網路建立測試帳號，快取位於本機私有暫存目錄。"""
import json
import os
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from http.cookies import SimpleCookie
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen


def session(base, project, index, cached):
    if cached and cached['until'] > time.time() + 180:
        return cached
    body = json.dumps(dict(email=f'{project}-{index}@load.example.test',
                           password='isolated-load-test-only')).encode()
    headers = {'Content-Type': 'application/json'}
    if not cached:
        try:
            with urlopen(Request(base+'/api/auth/register', body, headers), timeout=60) as response:
                if response.status != 201:
                    raise RuntimeError('註冊失敗')
        except HTTPError as error:
            if error.code != 409:
                raise
    if cached:
        headers.update({'Cookie': 'refresh='+cached['refresh'], 'X-Coupon-Request': '1'})
    action = 'refresh' if cached else 'login'
    try:
        with urlopen(Request(base+'/api/auth/'+action, b'{}' if cached else body, headers), timeout=60) as response:
            data = json.load(response)
            cookie = SimpleCookie(response.headers['Set-Cookie'])
            return dict(token=data['accessToken'], refresh=cookie['refresh'].value,
                        until=time.time()+data['expiresIn'])
    except HTTPError as error:
        if not cached or error.code != 401:
            raise
        return session(base, project, index, None)


def main(base, project, count, activity, directory):
    path = Path(directory, 'sessions.json')
    pool = json.loads(path.read_text()) if path.exists() else [None]*count

    def prepare(index):
        for attempt in range(3):
            try:
                return session(base, project, index, pool[index])
            except (TimeoutError, ConnectionError):
                if attempt == 2:
                    raise

    with ThreadPoolExecutor(max_workers=3) as workers:
        for index, item in enumerate(workers.map(prepare, range(count))):
            pool[index] = item
            if os.getenv('LOAD_DEMO') == '1' and (index+1) % 10 == 0:
                print('@demo progress', index+1, file=sys.stderr, flush=True)
    if os.getenv('DEMO_DIR'):
        path.write_text(json.dumps(pool))
    if activity:
        tokens = [item['token'] for item in pool[:count]]
        request = Request(f'{base}/api/activities/{activity}',
                          headers={'Authorization': 'Bearer '+tokens[0]})
        with urlopen(request, timeout=30) as response:
            if response.status != 200:
                raise RuntimeError('活動初始化失敗')
        json.dump(tokens, sys.stdout)


if __name__ == '__main__':
    base, project, count, activity, directory = sys.argv[1:]
    main(base, project, int(count), activity, directory)

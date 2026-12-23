"""建立本機 Compose 的專用管理帳號。"""
import getpass
import json
import os
import subprocess
import urllib.request
import uuid

base = f"http://127.0.0.1:{int(os.getenv('WEB_PORT', '8088'))}/api"
email = input('管理員 Email: ').strip()
password = getpass.getpass('新密碼（至少 15 字元）: ')
credentials = json.dumps(dict(email=email, password=password)).encode()


def post(path):
    request = urllib.request.Request(base + path, credentials, {'Content-Type': 'application/json'})
    with urllib.request.urlopen(request, timeout=10) as response:
        return response.read()


# 已存在的帳號會在註冊時中止，避免誤授權。
post('/auth/register')
token = json.loads(post('/auth/login'))['accessToken']
identity = urllib.request.Request(base + '/me', headers={'Authorization': 'Bearer ' + token})
with urllib.request.urlopen(identity, timeout=10) as response:
    account = uuid.UUID(json.load(response)['id'])
result = subprocess.check_output([
    'docker', 'compose', 'exec', '-T', 'db', 'psql', '-U', 'coupon', '-d', 'coupon', '-qAtc',
    f"UPDATE coupon.account SET role='ADMIN' WHERE id='{account}' RETURNING id"
], text=True)
if result.strip() != str(account):
    raise SystemExit('帳號已註冊，請核對 Compose 專案和連接埠。')
print('已建立管理員，可從首頁登入。')

"""從隔離 Compose 的標準輸入驗證 ECS，不輸出原始日誌。"""
import json
import sys


def field(row, path):
    if path in row:
        return row[path]
    value = row
    for part in path.split('.'):
        if not isinstance(value, dict):
            return None
        value = value.get(part)
    return value


rows = []
for line in sys.stdin:
    if not line.startswith('{'):
        continue
    row = json.loads(line)
    if str(field(row, 'log.logger')).startswith('lab.coupon.'):
        assert 'demo-test-passphrase' not in line and 'incorrect password' not in line
        assert 'Bearer ' not in line
        rows.append(row)

requests = [r for r in rows if r.get('message') == 'HTTP request completed']
assert any(field(r, 'http.route') == '/api/auth/login' and field(r, 'http.response.status_code') == 401
           and field(r, 'trace.id') and field(r, 'event.duration') is not None for r in requests), 'login failure'
assert any(field(r, 'http.response.status_code') == 403 and field(r, 'trace.id') for r in requests), 'forbidden'
for action, key in [('stock.ready', 'activity.id'), ('checkout.created', 'order.id'), ('PUBLISH_ACTIVITY', 'audit.id')]:
    assert any(field(r, 'event.action') == action and field(r, key)
               and field(r, 'transaction.result') == 'committed' for r in rows), action
assert any(r.get('message') == 'Coupon expiration completed' and field(r, 'coupon.count') for r in rows), 'expiry'
assert any(r.get('message') == 'Claim delivery committed' and field(r, 'coupon.created') is False
           for r in rows), 'redelivery'
print('ECS HTTP, transaction, expiry, redelivery and credential checks passed')

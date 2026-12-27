"""讀取本機 Compose 的發券帳務，回報差異，不修改資料。"""
import argparse
import json
import subprocess
import uuid

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('activity_id', type=uuid.UUID)
parser.add_argument('--project', help='Compose 專案名稱')
options = parser.parse_args()
activity = str(options.activity_id)
command = ['docker', 'compose']
if options.project:
    command += ['-p', options.project]


def run(service, *args):
    return subprocess.check_output(command + ['exec', '-T', service, *args], text=True).strip()


def redis_snapshot():
    prefix = 'coupon:{' + activity + '}:'
    script = """
        local stock = redis.pcall('GET', KEYS[1])
        local reserved = redis.pcall('HLEN', KEYS[2])
        local events = redis.pcall('XLEN', KEYS[3])
        if type(stock) == 'table' or type(reserved) == 'table' or type(events) == 'table' then
            return {'INVALID_KEY_TYPE'}
        end
        return {stock or false, reserved, events}
    """
    snapshot = run(
        'redis', 'redis-cli', '--json', 'EVAL', script, '3',
        prefix + 'stock',   # KEYS[1]
        prefix + 'claims',  # KEYS[2]
        prefix + 'events',  # KEYS[3]
    )
    return json.loads(snapshot)


before = redis_snapshot()
db = run('db', 'psql', '-U', 'coupon', '-d', 'coupon', '-Atc', f"""
    SELECT total, remaining, stock_state,
        (SELECT count(*) FROM coupon.issued_coupon WHERE activity_id = a.id)
    FROM coupon.coupon_activity a WHERE id = '{activity}'
""")
after = redis_snapshot()
if not db:
    parser.error('找不到活動')
total, db_stock, state, issued = db.split('|')
total, db_stock, issued = map(int, (total, db_stock, issued))
result = dict(activityId=activity, state=state, total=total, databaseRemaining=db_stock, issued=issued)
if before != after:
    result['result'] = 'CHANGED_DURING_CHECK'
else:
    issues = []
    if db_stock + issued != total:
        issues.append('DATABASE_TOTAL_MISMATCH')
    if len(after) == 1:
        issues.append('INVALID_REDIS_KEY_TYPE')
    else:
        raw_stock, reserved, events = after
        valid_digits = (
            isinstance(raw_stock, str)
            and raw_stock.isascii()
            and raw_stock.isdecimal()
            and len(raw_stock) <= 10
        )
        stock = int(raw_stock) if valid_digits else None
        if stock is not None and str(stock) != raw_stock:
            stock = None
        result.update(redisRemaining=stock, reserved=reserved, streamEvents=events,
                      reservedNotYetIssued=max(0, reserved - issued))
        if stock is None and (state != 'NEW' or reserved or events or issued):
            issues.append('REDIS_STOCK_MISSING_OR_INVALID')
        if stock is not None and stock + reserved != total:
            issues.append('REDIS_TOTAL_MISMATCH')
        if reserved != events:
            issues.append('STREAM_COUNT_MISMATCH')
        if issued > reserved:
            issues.append('ISSUED_EXCEEDS_RESERVATIONS')
    result.update(result='DIFFERENCE' if issues else 'COUNTS_MATCH', issues=issues)
print(json.dumps(result, indent=2))
sys_exit = 0 if result['result'] == 'COUNTS_MATCH' else 1
raise SystemExit(sys_exit)

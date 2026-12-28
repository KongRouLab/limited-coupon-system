"""由本機 Runner 在管理員確認後執行，只操作與一般站入口相符的 Compose 專案。"""
import json
import os
import subprocess
import sys
import time
import uuid
from urllib.error import URLError
from urllib.request import urlopen


def compose(*args):
    return subprocess.check_output(['docker', 'compose', *args], text=True, timeout=90).strip()


def db(sql):
    return compose('exec', '-T', 'db', 'psql', '-U', 'coupon', '-d', 'coupon',
                   '-v', 'ON_ERROR_STOP=1', '-qAtc', sql)


def redis(*args):
    return json.loads(compose('exec', '-T', 'redis', 'redis-cli', '--json', *args))


def drained(rows):
    queues = json.loads(compose('exec', '-T', 'rabbitmq', 'rabbitmqctl', '-q', 'list_queues',
                                'name', 'messages_ready', 'messages_unacknowledged', '--formatter=json'))
    required = {'coupon.issue', 'coupon.issue.dead'}
    empty = {q['name'] for q in queues if q['messages_ready'] == q['messages_unacknowledged'] == 0}
    if not required <= empty:
        return False
    for activity, count in rows:
        prefix = 'coupon:{' + activity + '}:'
        stream = prefix + 'events'
        if redis('HLEN', prefix + 'claims') != count or redis('XLEN', stream) != count:
            return False
        if redis('EXISTS', stream):
            groups = redis('XINFO', 'GROUPS', stream)
            groups = [dict(zip(g[::2], g[1::2])) if isinstance(g, list) else g for g in groups]
            if count and not any(g['name'] == 'coupon-relay' for g in groups):
                return False
            if any(g['pending'] != 0 or g['lag'] != 0 for g in groups):
                return False
    return True


def restore(web):
    compose('start', 'backend')
    compose('exec', '-T', 'web', 'nginx', '-s', 'reload')
    for _ in range(150):
        try:
            with urlopen('http://' + web + '/api/ready', timeout=3) as response:
                if json.load(response) is True:
                    return
        except (URLError, TimeoutError):
            pass
        time.sleep(2)
    raise RuntimeError('一般站後端未恢復就緒')


def reset(actor, web):
    if compose('port', 'web', '8080') != web or not web.startswith('127.0.0.1:'):
        raise RuntimeError('一般站入口不符')
    backend = compose('ps', '-q', 'backend').splitlines()
    if len(backend) != 1 or db(f"SELECT role FROM coupon.account WHERE id='{actor}'") != 'ADMIN':
        raise RuntimeError('一般站或管理員不符')
    committed = False
    try:
        try:
            # 停止所有一般站寫入者後，才可核對 Redis、RabbitMQ 及 PostgreSQL。
            compose('stop', 'backend')
            if compose('ps', '-q', 'backend'):
                raise RuntimeError('後端仍在執行')
            snapshot = db("""SELECT a.id, count(c.id) FROM coupon.coupon_activity a
                             LEFT JOIN coupon.issued_coupon c ON c.activity_id=a.id GROUP BY a.id""")
            rows = [(str(uuid.UUID(key)), int(n)) for key, n in
                    (line.split('|') for line in snapshot.splitlines())]
            if not drained(rows):
                return 'pending'
            new_id = uuid.uuid4()
            db(f"""BEGIN;
                DELETE FROM coupon.purchase_order;
                DELETE FROM coupon.issued_coupon;
                DELETE FROM coupon.coupon_activity;
                INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
                VALUES ('{new_id}', '本機展示優惠券', 10, 10, now(), now()+interval '1 hour', 100);
                INSERT INTO coupon.admin_action(id,actor,action,target,occurred_at)
                VALUES (gen_random_uuid(),'{actor}','RESET_DEMO','{new_id}',now());
                COMMIT;""")
            committed = True
            # 提交後只刪舊 UUID 的鍵，失敗也不會讓舊活動重新取得庫存。
            for activity, _ in rows:
                prefix = 'coupon:{' + activity + '}:'
                keys = compose('exec', '-T', 'redis', 'redis-cli', '--scan', '--pattern', prefix+'*')
                names = [key for key in keys.splitlines() if key.startswith(prefix)]
                for i in range(0, len(names), 200):
                    redis('DEL', *names[i:i+200])
        finally:
            restore(web)
    except Exception as error:
        if committed:
            print('資料庫已提交，後續清理或恢復失敗：', type(error).__name__, file=sys.stderr)
            return 'partial'
        raise
    return str(new_id)


if __name__ == '__main__':
    if os.environ.get('DEMO_RESET_CONFIRM') != 'RESET':
        raise SystemExit('請從管理後台確認重置')
    print(reset(uuid.UUID(sys.argv[1]), os.environ['DEMO_WEB']))

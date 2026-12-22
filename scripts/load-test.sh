#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
project="coupon-load-$(openssl rand -hex 5)"
export WEB_PORT=0
DB_PASSWORD="$(openssl rand -hex 24)"
RABBIT_PASSWORD="$(openssl rand -hex 24)"
JWT_SECRET="$(openssl rand -base64 32)"
export DB_PASSWORD RABBIT_PASSWORD JWT_SECRET
accounts="${LOAD_ACCOUNTS:-40}"
stock="${LOAD_STOCK:-10}"
replicas="${LOAD_REPLICAS:-2}"
if [[ ! "$replicas" =~ ^[1-9]$ ]]; then
    echo 'LOAD_REPLICAS 必須介於 1 到 9。' >&2
    exit 2
fi
if [[ ! "$accounts" =~ ^[1-9][0-9]{0,2}$ || ! "$stock" =~ ^[1-9][0-9]{0,2}$ ]] || (( stock >= accounts )); then
    echo '需要正整數且壓測帳號數大於庫存。' >&2
    exit 2
fi
compose() { docker compose -p "$project" "$@"; }
db() { compose exec -T db psql -q -U coupon -d coupon -v ON_ERROR_STOP=1 -Atc "$1"; }
cleanup() {
    result=$?
    rm -f "$fixtures/tokens.json"
    rmdir "$fixtures"
    if (( result != 0 )); then compose logs --tail 30 || true; fi
    compose down -v >/dev/null || exit 1
    exit "$result"
}
docker info >/dev/null
fixtures="$(mktemp -d)"
trap cleanup EXIT
compose up --build -d --scale "backend=$replicas"
base="http://$(compose port web 8080)"
for container in $(compose ps -q backend); do
    ip="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$container")"
    ready=0
    for attempt in {1..45}; do
        if compose exec -T web wget -qO- -T 2 "http://$ip:8081/actuator/health/readiness" >/dev/null; then
            ready=1
            break
        fi
        sleep 2
    done
    (( ready )) || { echo "後端副本 $container 未就緒。" >&2; exit 1; }
done
activity="$(db "INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd) VALUES (gen_random_uuid(),'load test',$stock,$stock,now()-interval '1 minute',now()+interval '1 hour',100) RETURNING id")"
(umask 077; python3 - "$base" "$project" "$accounts" "$activity" > "$fixtures/tokens.json" <<'PY'
import json
import sys
from urllib.request import Request, urlopen

base, project, count, activity = sys.argv[1:]
tokens = []
for index in range(int(count)):
    body = json.dumps(dict(email=f'{project}-{index}@load.example.test',
                           password='isolated-load-test-only')).encode()
    for action, status in [('register', 201), ('login', 200)]:
        request = Request(f'{base}/api/auth/{action}', data=body,
                          headers={'Content-Type': 'application/json'})
        with urlopen(request, timeout=10) as response:
            assert response.status == status
            if action == 'login':
                tokens.append(json.load(response)['accessToken'])

request = Request(f'{base}/api/activities/{activity}',
                  headers={'Authorization': f'Bearer {tokens[0]}'})
with urlopen(request, timeout=10) as response:
    assert response.status == 200
json.dump(tokens, sys.stdout)
PY
)
docker pull grafana/k6:1.0.0 >/dev/null
db_stats() {
    db "SELECT xact_commit, tup_inserted, tup_updated, blks_read, blks_hit FROM pg_stat_database WHERE datname=current_database()"
}
echo "環境 $(docker info -f '{{.OSType}}/{{.Architecture}} CPU={{.NCPU}} memory={{.MemTotal}}')"
echo "後端副本 ${replicas}，帳號與同時 VU 數 ${accounts}，庫存 $stock"
echo "資料庫壓測前快照 commit|insert|update|block_read|cache_hit $(db_stats)"
docker run --rm --network "${project}_default" -v "$PWD/loadtest:/scripts:ro" \
    --user "$(id -u):$(id -g)" -v "$fixtures:/fixtures:ro" \
    -e BASE_URL=http://web:8080 -e ACTIVITY_ID="$activity" -e RUN_ID="$project" -e ACCOUNTS="$accounts" -e STOCK="$stock" \
    grafana/k6:1.0.0 run /scripts/claim.js
drained=0
for attempt in {1..45}; do
    issued="$(db "SELECT count(*) FROM coupon.issued_coupon WHERE activity_id='$activity'")"
    if [[ "$issued" == "$stock" ]] && \
        compose exec -T redis redis-cli --json XINFO GROUPS "coupon:{$activity}:events" |
            jq -e 'map(if type == "array" then . as $row | reduce range(0; length; 2) as $i ({}; .[$row[$i]] = $row[$i+1]) else . end) |
                any(.name == "coupon-relay" and .pending == 0 and .lag == 0)' >/dev/null && \
        compose exec -T rabbitmq rabbitmqctl -q list_queues name messages_ready messages_unacknowledged --formatter=json |
            jq -e '[.[] | select(.name == "coupon.issue" or .name == "coupon.issue.dead")] |
                length == 2 and all(.messages_ready == 0 and .messages_unacknowledged == 0)' >/dev/null; then
        drained=1
        break
    fi
    sleep 1
done
(( drained )) || { echo '等待發券與佇列清空逾時。' >&2; exit 1; }
db_remaining="$(db "SELECT remaining FROM coupon.coupon_activity WHERE id='$activity'")"
redis_remaining="$(compose exec -T redis redis-cli GET "coupon:{$activity}:stock")"
unique="$(db "SELECT count(DISTINCT account_id) FROM coupon.issued_coupon WHERE activity_id='$activity'")"
events="$(compose exec -T redis redis-cli XLEN "coupon:{$activity}:events")"
echo "正式發券 ${issued}，唯一帳號 ${unique}，Redis 剩餘 ${redis_remaining}，DB 剩餘 ${db_remaining}，事件 $events"
echo "資料庫壓測後快照 commit|insert|update|block_read|cache_hit $(db_stats)"
for container in $(compose ps -q backend); do
    docker logs "$container" 2>&1 | jq -Rr 'fromjson? | select(.message == "Claim request queued") | .["service.node.name"] // .["host.hostname"] // "queued"' |
        awk -v container="$container" 'END { print "後端容器 " container " QUEUED 日誌筆數 " NR }'
done
[[ "$issued" == "$stock" && "$unique" == "$stock" && "$events" == "$stock" && "$redis_remaining" == 0 && "$db_remaining" == 0 ]]

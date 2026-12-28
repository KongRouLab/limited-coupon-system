#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export WEB_PORT=0
if [[ -n "${DEMO_DIR:-}" ]]; then
    project="${DEMO_PROJECT:?}"
    [[ "$project" =~ ^coupon-load-[0-9a-f]{16}$ && -d "$DEMO_DIR" ]] || exit 2
else
    project="coupon-load-$(openssl rand -hex 5)"
    DB_PASSWORD="$(openssl rand -hex 24)"
    RABBIT_PASSWORD="$(openssl rand -hex 24)"
    JWT_SECRET="$(openssl rand -base64 32)"
    export DB_PASSWORD RABBIT_PASSWORD JWT_SECRET
fi
accounts="${LOAD_ACCOUNTS:-40}"
stock="${LOAD_STOCK:-10}"
replicas="${LOAD_REPLICAS:-2}"
rate="${LOAD_RATE:-0}"
seconds="${LOAD_SECONDS:-60}"
if [[ ! "$rate" =~ ^(0|[1-9][0-9]?)$ || ! "$seconds" =~ ^[1-9][0-9]{0,2}$ ]]; then
    echo 'LOAD_RATE 需為 0 至 99，LOAD_SECONDS 需為 1 至 999。' >&2
    exit 2
fi
if (( rate > 0 )); then
    accounts=$((rate * seconds))
    stock="${LOAD_STOCK:-$((accounts + 30))}"
fi
if [[ ! "$replicas" =~ ^[1-9]$ ]]; then
    echo 'LOAD_REPLICAS 必須介於 1 到 9。' >&2
    exit 2
fi
if [[ ! "$accounts" =~ ^[1-9][0-9]{0,2}$ || ! "$stock" =~ ^[1-9][0-9]{0,2}$ ]]; then
    echo '帳號數與庫存須介於 1 到 999。' >&2
    exit 2
fi
if [[ "${LOAD_REPLAY:-0}" == 1 ]]; then
    accounts=1
    stock=1
    rate=0
elif (( rate > 0 && stock <= accounts || rate == 0 && stock >= accounts )); then
    echo '持續發券的庫存需大於請求數，尖峰搶券的庫存需小於請求數。' >&2
    exit 2
fi
expected_issued="$stock"
if (( rate > 0 )); then expected_issued="$accounts"; fi
expected_remaining=$((stock - expected_issued))
compose() { docker compose -p "$project" "$@"; }
db() { compose exec -T db psql -q -U coupon -d coupon -v ON_ERROR_STOP=1 -Atc "$1"; }
cleanup() {
    result=$?
    rm -f "$fixtures/tokens.json"
    rmdir "$fixtures"
    if [[ -n "${DEMO_DIR:-}" ]]; then exit "$result"; fi
    if (( result != 0 )); then compose logs --tail 30 || true; fi
    compose down -v >/dev/null || exit 1
    exit "$result"
}
docker info >/dev/null
fixtures="$(mktemp -d)"
trap cleanup EXIT
if [[ -z "${DEMO_DIR:-}" || "${DEMO_WARM:-}" == 1 ]]; then
    compose up --build -d --scale "backend=$replicas"
    for container in $(compose ps -q backend); do
        ip="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$container")"
        ready=0
        for attempt in {1..90}; do
            if compose exec -T web wget -qO- -T 2 "http://$ip:8081/actuator/health/readiness" >/dev/null 2>&1; then
                ready=1
                break
            fi
            sleep 2
        done
        (( ready )) || { echo "後端副本 $container 未就緒。" >&2; exit 1; }
    done
    docker image inspect grafana/k6:1.0.0 >/dev/null 2>&1 || docker pull grafana/k6:1.0.0 >/dev/null
fi
base="http://$(compose port web 8080)"
demo() {
    if [[ "${LOAD_DEMO:-0}" == 1 ]]; then echo "@demo $*"; fi
}
if [[ "${DEMO_WARM:-}" == 1 && -n "${DEMO_DIR:-}" ]]; then
    demo prepare 300 0 "$replicas"
    (umask 077; python3 scripts/demo-accounts.py "$base" "$project" 300 "" "$DEMO_DIR")
    exit 0
fi
demo prepare "$accounts" "$stock" "$replicas"
activity="$(db "INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd) VALUES (gen_random_uuid(),'load test',$stock,$stock,now()-interval '1 minute',now()+interval '1 hour',100) RETURNING id")"
(umask 077; python3 scripts/demo-accounts.py "$base" "$project" "$accounts" "$activity" "${DEMO_DIR:-$fixtures}" > "$fixtures/tokens.json")
db_stats() {
    db "SELECT xact_commit, tup_inserted, tup_updated, blks_read, blks_hit FROM pg_stat_database WHERE datname=current_database()"
}
echo "環境 $(docker info -f '{{.OSType}}/{{.Architecture}} CPU={{.NCPU}} memory={{.MemTotal}}')"
if (( rate > 0 )); then
    echo "後端副本 ${replicas}，每秒 ${rate} 筆、持續 ${seconds} 秒，帳號 ${accounts}，庫存 $stock"
else
    echo "後端副本 ${replicas}，帳號與同時 VU 數 ${accounts}，庫存 $stock"
fi
echo "資料庫壓測前快照 commit|insert|update|block_read|cache_hit $(db_stats)"
run_load() {
    docker run --rm --network "${project}_default" -v "$PWD/loadtest:/scripts:ro" \
        --user "$(id -u):$(id -g)" -v "$fixtures:/fixtures:ro" \
        -e LOAD_DEMO -e BASE_URL=http://web:8080 -e ACTIVITY_ID="$activity" -e RUN_ID="$project" -e ACCOUNTS="$accounts" -e STOCK="$stock" \
        -e CLAIMS_PER_SECOND="$rate" -e LOAD_SECONDS="$seconds" grafana/k6:1.0.0 run --log-format raw --log-output stdout /scripts/claim.js
}
load_status=0
started="$(date +%s)"
backends="$(compose ps -q backend)"
node_counts() {
    local container count index=0
    for container in $backends; do
        count="$(docker logs "$container" 2>&1 | jq -Rr --arg id "$activity" 'fromjson? | select(.message == "Claim request queued" and (.["activity.id"] // .activity.id) == $id) | 1' |
            awk 'END { print NR }')" || return 1
        echo "後端容器 $container QUEUED 日誌筆數 $count"
        demo node "$index" "$count"
        index=$((index + 1))
    done
}
sample_demo() {
    local remaining counts queues
    remaining="$(compose exec -T redis redis-cli GET "coupon:{$activity}:stock")" || return 1
    counts="$(db "SELECT count(*) FROM coupon.issued_coupon WHERE activity_id='$activity'")" || return 1
    [[ "$remaining" =~ ^[0-9]+$ ]] || return 1
    demo sample "$remaining" "$counts"
    node_counts || return 1
    queues="$(compose exec -T rabbitmq rabbitmqctl -q list_queues name messages_ready messages_unacknowledged --formatter=json |
        jq -er '[.[] | select(.name == "coupon.issue" or .name == "coupon.issue.dead")] |
            select(length == 2) | [(map(.messages_ready)|add), (map(.messages_unacknowledged)|add)] | @tsv')" || return 1
    demo queue "$queues"
}
if [[ "${LOAD_DEMO:-0}" == 1 ]]; then
    demo run
    run_load &
    load_pid=$!
    while kill -0 "$load_pid" 2>/dev/null; do
        sample_demo || demo missing
        sleep 1
    done
    wait "$load_pid" || load_status=$?
    demo drain
elif (( rate > 0 )); then
    run_load &
    load_pid=$!
    while kill -0 "$load_pid" 2>/dev/null; do
        sample="$(db "SELECT
            (SELECT count(*) FROM coupon.issued_coupon WHERE activity_id='$activity'),
            count(*) FILTER (WHERE state='active'), count(*)
            FROM pg_stat_activity WHERE datname=current_database()
            AND backend_type='client backend' AND pid<>pg_backend_pid()")"
        retained="$(compose exec -T redis redis-cli XLEN "coupon:{$activity}:events")"
        echo "持續採樣 elapsed_s=$(( $(date +%s) - started )) issued|pg_active|pg_clients=$sample stream_length=$retained"
        sleep 5
    done
    wait "$load_pid" || load_status=$?
else
    run_load || load_status=$?
fi
requests_finished="$(date +%s)"
drained=0
for attempt in {1..45}; do
    issued="$(db "SELECT count(*) FROM coupon.issued_coupon WHERE activity_id='$activity'")"
    if [[ "${LOAD_DEMO:-0}" == 1 ]]; then sample_demo || demo missing; fi
    if [[ "$issued" == "$expected_issued" ]] && \
        compose exec -T redis redis-cli --json XINFO GROUPS "coupon:{$activity}:events" |
            jq -e 'map(
                if type == "array" then
                    . as $row |
                    reduce range(0; length; 2) as $i (
                        {};
                        .[$row[$i]] = $row[$i+1]
                    )
                else
                    .
                end
            ) |
                any(.name == "coupon-relay" and .pending == 0 and .lag == 0)' >/dev/null && \
        compose exec -T rabbitmq rabbitmqctl -q list_queues name messages_ready messages_unacknowledged --formatter=json |
            jq -e '[.[] | select(.name == "coupon.issue" or .name == "coupon.issue.dead")] |
                length == 2 and all(.messages_ready == 0 and .messages_unacknowledged == 0)' >/dev/null; then
        drained=1
        break
    fi
    sleep 1
done

db_remaining="$(db "SELECT remaining FROM coupon.coupon_activity WHERE id='$activity'")"
redis_remaining="$(compose exec -T redis redis-cli GET "coupon:{$activity}:stock")"
unique="$(db "SELECT count(DISTINCT account_id) FROM coupon.issued_coupon WHERE activity_id='$activity'")"
events="$(compose exec -T redis redis-cli XLEN "coupon:{$activity}:events")"
demo final "$issued" "$unique" "$redis_remaining" "$db_remaining" "$events" "$drained"
(( drained )) || { echo '等待發券與佇列清空逾時。' >&2; exit 1; }
echo "正式發券 ${issued}，唯一帳號 ${unique}，Redis 剩餘 ${redis_remaining}，DB 剩餘 ${db_remaining}，事件 $events"
echo "偵測 k6 結束至核對佇列清空 $(( $(date +%s) - requests_finished )) 秒"
echo "資料庫壓測後快照 commit|insert|update|block_read|cache_hit $(db_stats)"
node_counts
[[ "$issued" == "$expected_issued" && "$unique" == "$expected_issued" && "$events" == "$expected_issued" &&
    "$redis_remaining" == "$expected_remaining" && "$db_remaining" == "$expected_remaining" ]]
exit "$load_status"

#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
export WEB_PORT=0
export COUPON_EXPIRATION_POLL_MS=1000
DB_PASSWORD="$(openssl rand -hex 24)"
export DB_PASSWORD
RABBIT_PASSWORD="$(openssl rand -hex 24)"
export RABBIT_PASSWORD
JWT_SECRET="$(openssl rand -base64 32)"
export JWT_SECRET
project="coupon-check-$(openssl rand -hex 8)"
compose() { docker compose -p "$project" -f compose.yml "$@"; }

compose config -q
docker info >/dev/null
cleanup() {
  result=$?
  if [ "$result" -ne 0 ]; then compose logs --tail 200 || true; fi
  compose down -v || exit 1
  exit "$result"
}
trap cleanup EXIT
compose up --build -d

base="http://$(compose port web 8080)"
verify_ready() {
  for attempt in {1..45}; do
    if [ "$(curl -fs --max-time 3 "$base/api/ready")" = true ]; then
      count=$(compose exec -T db psql -U coupon -d coupon -Atc \
        "SELECT count(*) FROM public.flyway_schema_history WHERE version='1' AND success")
      [ "$count" = 1 ] || { echo "Unexpected V1 migration count: $count"; return 1; }
      return 0
    fi
    sleep 2
  done
  echo "Backend readiness timeout" >&2
  return 1
}
verify_ready
curl -fsS --max-time 5 "$base/" | grep -q '限量優惠券'
python3 scripts/check-auth.py "$base"
python3 scripts/check-activity.py "$base" "$project" initial
python3 scripts/check-claim.py "$base" "$project"
python3 scripts/check-my-coupons.py "$base" "$project"
python3 scripts/check-checkout.py "$base" "$project"
compose logs --no-log-prefix backend | python3 scripts/check-logging.py
compose restart backend
verify_ready
python3 scripts/check-activity.py "$base" "$project" restarted
echo "Phase 1 through 7 and Phase 11 checks passed"

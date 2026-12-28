#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
command -v node >/dev/null
docker info >/dev/null
if [[ ! -e .env ]]; then
    echo "DB_PASSWORD=$(openssl rand -hex 24)" > .env
fi
grep -q '^JWT_SECRET=' .env || echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env
grep -q '^RABBIT_PASSWORD=' .env || echo "RABBIT_PASSWORD=$(openssl rand -hex 24)" >> .env
export WEB_PORT=0
docker compose up --build -d
DEMO_WEB="$(docker compose port web 8080)"
export DEMO_WEB
for attempt in {1..150}; do
    if curl -fs --max-time 3 "http://$DEMO_WEB/api/ready" | grep -q true; then break; fi
    sleep 2
done
curl -fsS --max-time 5 "http://$DEMO_WEB/api/ready" | grep -q true

# 只把隔離專案的隨機密碼傳給預熱與壓測程序。
DEMO_DIR="$(mktemp -d)"
DEMO_PROJECT="coupon-load-$(openssl rand -hex 8)"
DB_PASSWORD="$(openssl rand -hex 24)"
RABBIT_PASSWORD="$(openssl rand -hex 24)"
JWT_SECRET="$(openssl rand -base64 32)"
export DEMO_DIR DEMO_PROJECT DB_PASSWORD RABBIT_PASSWORD JWT_SECRET
cleanup() {
    rm -f "$DEMO_DIR/sessions.json" "$DEMO_DIR/tokens.json"
    rmdir "$DEMO_DIR"
    docker compose -p "$DEMO_PROJECT" down -v
}
trap cleanup EXIT
node frontend/demo.mjs

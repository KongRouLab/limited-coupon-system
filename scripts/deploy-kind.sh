#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

cluster=coupon-phase9
: "${COUPON_KUBECONFIG:?請指定專用 kind 叢集的 kubeconfig}"
kube() { kubectl --kubeconfig "$COUPON_KUBECONFIG" --context "kind-$cluster" "$@"; }
app() { kube -n coupon "$@"; }

if [[ "$(kubectl --kubeconfig "$COUPON_KUBECONFIG" config current-context)" != "kind-$cluster" ]]; then
    echo "請使用 $cluster 專用 kubeconfig。" >&2
    exit 1
fi
kube get node "$cluster-control-plane" >/dev/null
docker build -t coupon-backend:kind backend
docker build -t coupon-web:kind frontend
kind load docker-image --name "$cluster" coupon-backend:kind coupon-web:kind

kube create namespace coupon --dry-run=client -o yaml | kube apply -f -
if [[ -z "$(app get secret coupon-secrets --ignore-not-found -o name)" ]]; then
    python3 - <<'PY' | app create -f -
import base64
import json
import secrets

data = {
    'DB_PASSWORD': secrets.token_hex(24),
    'RABBIT_PASSWORD': secrets.token_hex(24),
    'JWT_SECRET': base64.b64encode(secrets.token_bytes(32)).decode(),
}
print(json.dumps(dict(apiVersion='v1', kind='Secret', metadata=dict(name='coupon-secrets'), stringData=data)))
PY
fi
app apply -f deploy/kind/dependencies.yaml
for service in db redis rabbitmq; do
    app rollout status "statefulset/$service" --timeout=180s
done
existing="$(app get deployment -o name)"
app apply -f deploy/kind/app.yaml
for deployment in deployment.apps/backend deployment.apps/web; do
    if grep -Fxq "$deployment" <<< "$existing"; then
        app rollout restart "$deployment"
    fi
done
app rollout status deployment/backend --timeout=240s
app rollout status deployment/web --timeout=180s
app get deployments,pods,pvc

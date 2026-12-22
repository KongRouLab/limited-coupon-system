# 限量優惠券系統

[開發計畫](docs/開發計畫.md) · [測試與開發紀錄](docs/log.md)

Vue 與 Spring Boot 的本機展示專案，涵蓋註冊登入、限量搶券、非同步發券與結帳核銷。

## 本機啟動

需要可拉取映像與套件的 Docker Compose 環境。首次啟動時在根目錄建立本機專用密碼，重啟沿用同一份 .env。

```sh
test -e .env || (umask 077 && echo "DB_PASSWORD=$(openssl rand -hex 24)" > .env)
# 既有 .env 保留原密碼，只補缺少的簽章金鑰
grep -q '^JWT_SECRET=' .env || echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env
grep -q '^RABBIT_PASSWORD=' .env || echo "RABBIT_PASSWORD=$(openssl rand -hex 24)" >> .env
docker compose up --build -d
docker compose logs backend
curl -fsS http://127.0.0.1:8088/api/ready
```

後端啟動後應回傳 true。開啟 http://127.0.0.1:8088/ 檢查首頁。使用 docker compose down 停止並保留資料卷。

## 測試與建置

- Java 25，在 backend 執行 ./mvnw verify。
- Node 24，在 frontend 執行 npm ci，再執行 npm test 和 npm run build。
- CI 建置兩個映像並執行單測，檢查空庫遷移及重啟後的就緒回應。Flyway 歷史表固定在 public，業務資料表使用 coupon schema。

## 跨階段整合驗證

測試會自動分配本機連接埠。在根目錄執行 `bash scripts/verify-phase1.sh`。腳本使用獨立的 Compose 專案與暫存資料卷，建置映像、執行單測、檢查首頁、API 與 Flyway V1 成功紀錄，重啟後端再查一次。結束時移除本次測試的容器與資料卷。GitHub Actions 使用同一支腳本。

## Phase 2 身分驗證

本機使用 HTTP，Compose 只對 loopback 開放並關閉 Cookie Secure。其他部署使用 HTTPS，保留後端預設 Secure。金鑰由環境提供，不可提交 .env。整合驗證另需 Python 3。

| 方法與路徑 | 輸入 | 成功結果 |
| --- | --- | --- |
| POST /api/auth/register | JSON email、password（至少 15 個字元，最多 256 個 UTF-16 單位） | 201，Email 不分大小寫，重複回 409 |
| POST /api/auth/login | 同上 | 200，accessToken、expiresIn 及 HttpOnly Cookie |
| POST /api/auth/refresh | Cookie 和 X-Coupon-Request: 1 | 200，更新 JWT 與 Cookie |
| POST /api/auth/logout | Cookie 和 X-Coupon-Request: 1 | 204，清除本次登入的續期資格 |
| GET /api/me | Authorization: Bearer 加上 JWT | 200，回傳登入者 id |

JWT 有效 15 分鐘。續期憑證每次成功輪替後重新計算 7 天。詳見 [登出和續期的競態條件](docs/登出與續期的競態條件.md)。Vue 會在 access token 到期時嘗試續期。

持久層採用 [JPA Entity 與 Repository](docs/JPA持久層選型.md)。

## Phase 3 優惠券活動

啟動 Compose 時一併啟動 Redis 8.12，保留原本 .env。登入後使用 Bearer JWT 呼叫以下端點。

- GET /api/activities?page=0，每頁 20 筆，依開始時間與 UUID 排序。
- GET /api/activities/{id}，不存在時回 404。

時間為 UTC，面額 faceValueTwd 使用新台幣整元。新資料庫的清單為空，管理後台尚未實作。詳見 [活動庫存初始化](docs/活動庫存初始化.md)。

執行 `bash scripts/verify-phase1.sh` 會一併驗證前三階段。另可在 backend 以 `./mvnw -Dtest=ActivityStockIT test` 執行 Testcontainers Redis 測試。兩者皆需要 Docker。

## Phase 4 領券預扣

登入後呼叫 `POST /api/activities/{id}/claims`，帶上 Bearer JWT 和 `Idempotency-Key`。成功回 202 與待轉送事件 ID。[API 行為、限流與 Redis 設計](docs/領券預扣.md)

## Phase 5 非同步發券

新增 RabbitMQ。既有 .env 須補 RABBIT_PASSWORD。登入後呼叫 `GET /api/activities/{id}/claims/me` 查詢發券結果。發券狀態、重試與人工對帳見 [非同步發券](docs/非同步發券.md)。

## Phase 6 我的優惠券

登入後呼叫 `GET /api/coupons/me?page=0` 查詢本人票券。券自正式發放起生效 7 天，詳見 [我的優惠券](docs/我的優惠券.md)。

## Phase 7 結帳與核銷

登入後查詢 `GET /api/products`，使用 `POST /api/orders` 送出結帳。詳見 [結帳與核銷](docs/結帳與核銷.md)。

## Phase 8 Vue 前端

Compose 啟動後開啟 http://localhost:8088/，可註冊登入、查看活動、領券、查票券與結帳。服務狀態移至 `/health`。全新資料庫沒有活動，須先載入活動資料才有券可領。

### 載入展示活動

等 `/api/ready` 回傳 `true` 後執行下列指令。每次會建立一個有效 1 小時、限量 10 張、面額 100 元的活動。商品由 Flyway V6 建立。

```bash
docker compose exec -T db psql -U coupon -d coupon -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
VALUES (gen_random_uuid(), '本機展示優惠券', 10, 10, now(), now()+interval '1 hour', 100);
SQL
```

1. 在首頁註冊並登入。
2. 開啟活動頁領券，等「排隊中」轉為「已領取」。
3. 在「我的優惠券」確認票券可用。
4. 到結帳頁選一件 80 元的方格筆記本，套用 100 元優惠券。訂單應實付 0 元，原券在「我的優惠券」顯示已使用。

## Phase 9 部署與壓測

使用 Docker、kind、kubectl 與 Python 3 建立專用 kind 叢集。

```bash
export COUPON_KUBECONFIG="$PWD/.coupon-kind.local"
kind create cluster --name coupon-phase9 --kubeconfig "$COUPON_KUBECONFIG" --wait 120s
bash scripts/deploy-kind.sh
python3 scripts/check-kind.py
kubectl --kubeconfig "$COUPON_KUBECONFIG" --context kind-coupon-phase9 -n coupon port-forward service/web 8088:8080
```

在有 Docker Compose、curl、jq、Python 3 與 OpenSSL 的環境執行 `bash scripts/load-test.sh`，預設讓 40 個帳號競爭 10 張券，並核對正式發券、兩邊庫存與佇列。

```bash
# 300 個帳號競爭 10 張券
LOAD_ACCOUNTS=300 bash scripts/load-test.sh

# 每秒 5 筆、持續 60 秒，預設 330 張庫存
LOAD_RATE=5 LOAD_SECONDS=60 bash scripts/load-test.sh
```

持續發券模式每筆請求使用不同帳號，帳號數由速率乘以秒數決定。庫存須大於該數量，預設多留 30 張。腳本會記錄 PostgreSQL 活躍連線、已發券筆數與 Redis Stream 長度的採樣，並在佇列清空後核對兩邊的剩餘庫存。

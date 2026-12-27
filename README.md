# 限量優惠券系統 Demo

Vue 與 Spring Boot 的本機展示專案。用 Redis Lua 原子預扣庫存，經 RabbitMQ 非同步發券，再由 PostgreSQL 唯一約束防止同一帳號重複領券。結帳時，核銷與建單共用一筆交易。

[本機啟動](#本機啟動) · [管理後台](#管理後台) · [API 速查](#api-速查) · [測試與建置](#測試與建置) · [壓測](#壓測) · [Kubernetes 部署](#kubernetes-部署) · [專案 Wiki](docs/首頁.md)

## 本機啟動

一般展示只需啟動 Docker Compose，無須建立 Kubernetes 叢集。以下指令在專案根目錄執行，使用 OpenSSL 產生密碼、curl 檢查服務。

### 啟動服務

Compose 會一併啟動 PostgreSQL、Redis 8.12 與 RabbitMQ，請確認環境可下載映像與套件。首次啟動時在根目錄建立本機專用密碼，重啟沿用同一份 `.env`。

```sh
test -e .env || (umask 077 && echo "DB_PASSWORD=$(openssl rand -hex 24)" > .env)
# 既有 .env 保留原密碼，只補缺少的 JWT 金鑰與 RabbitMQ 密碼
grep -q '^JWT_SECRET=' .env || echo "JWT_SECRET=$(openssl rand -base64 32)" >> .env
grep -q '^RABBIT_PASSWORD=' .env || echo "RABBIT_PASSWORD=$(openssl rand -hex 24)" >> .env
docker compose up --build -d
docker compose logs backend
curl -fsS http://127.0.0.1:8088/api/ready
```

等 `/api/ready` 回傳 `true` 後，開啟 [首頁](http://127.0.0.1:8088/) 或 [服務狀態](http://127.0.0.1:8088/health)。若後端仍在啟動，稍後重試最後一行。

全新資料庫已有展示商品，活動清單則是空的。可以執行下方 SQL 快速建立活動，也可以透過[管理後台](#管理後台)建立並發布。

### 載入展示活動

以下指令每次會建立一個有效 1 小時、限量 10 張、面額 100 元的活動。商品由 Flyway V6 建立。

```bash
docker compose exec -T db psql -U coupon -d coupon -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO coupon.coupon_activity(id,title,total,remaining,starts_at,ends_at,face_value_twd)
VALUES (gen_random_uuid(), '本機展示優惠券', 10, 10, now(), now()+interval '1 hour', 100);
SQL
```

### 領券與結帳

1. 在[首頁](http://127.0.0.1:8088/)註冊並登入，密碼至少 15 個字元。
2. 開啟活動頁領券，等「排隊中」轉為「已領取」。
3. 在「我的優惠券」確認票券可用。
4. 到結帳頁選一件 80 元的方格筆記本，套用 100 元優惠券。訂單應實付 0 元，原券在「我的優惠券」顯示已使用。

### 管理後台

在專案根目錄啟動本機 Compose 後執行 `python3 scripts/create-admin.py`，依提示輸入新帳號與密碼。若自訂 `WEB_PORT`，請將同一連接埠匯出為環境變數。指令先註冊專用帳號，再依登入取得的 UUID 在本機資料庫授權。已註冊信箱會被拒絕。使用該帳號登入首頁後點選「管理後台」。

- `/admin/activities` 可編輯草稿，發布後規則固定。資料庫正式發券量依總量減資料庫餘量計算，Redis 顯示預扣後餘量，未初始化時顯示未知。
- `/admin/products` 支援名稱、SKU 和狀態篩選。新商品預設下架，可重新上架。舊版 API 呼叫者省略 `expectedUnitPriceTwd` 時沿用結帳當下的價格。
- `/admin/actions` 顯示活動和商品的異動時間、操作帳號與目標。管理 API 每次都從資料庫核對角色。

### 停止服務

在專案根目錄執行 `docker compose down`，保留資料卷供下次啟動使用。此指令只處理目前的 Compose 專案。

## API 速查

### 身分驗證

本機使用 HTTP，Compose 只對 loopback 開放並關閉 Cookie Secure。其他部署使用 HTTPS，保留後端預設 Secure。金鑰由環境提供，不可提交 `.env`。

| 方法與路徑 | 輸入 | 成功結果 |
| --- | --- | --- |
| POST /api/auth/register | JSON email、password（至少 15 個字元，最多 256 個 UTF-16 單位） | 201，Email 不分大小寫，重複回 409 |
| POST /api/auth/login | 同上 | 200，accessToken、expiresIn 及 HttpOnly Cookie |
| POST /api/auth/refresh | Cookie 和 X-Coupon-Request: 1 | 200，更新 JWT 與 Cookie |
| POST /api/auth/logout | Cookie 和 X-Coupon-Request: 1 | 204，清除本次登入的續期資格 |
| GET /api/me | Authorization: Bearer 加上 JWT | 200，回傳登入者 id 與 role |

JWT 有效 15 分鐘。續期憑證每次成功輪替後重新計算 7 天。詳見 [登出和續期的競態條件](docs/登出與續期的競態條件.md)。Vue 在缺少 access token 或收到 401 時嘗試續期。

### 活動、領券與結帳

以下請求都要帶上 `Authorization: Bearer <JWT>`。活動時間使用 UTC，面額 `faceValueTwd` 以新台幣整元計算。

| 操作 | 方法與路徑 | 行為 |
| --- | --- | --- |
| 活動清單 | `GET /api/activities?page=0` | 每頁 20 筆，依開始時間與 UUID 排序 |
| 活動詳情 | `GET /api/activities/{id}` | 查無活動回 404，詳見[庫存初始化](docs/活動庫存初始化.md) |
| 領券 | `POST /api/activities/{id}/claims` | 帶上 `Idempotency-Key`。202 表示已受理，回傳事件 ID。詳見[領券預扣與限流](docs/領券預扣.md) |
| 查詢發券結果 | `GET /api/activities/{id}/claims/me` | `QUEUED` 表示排隊中，`ISSUED` 表示已正式發券。詳見[非同步發券與對帳](docs/非同步發券.md) |
| 我的優惠券 | `GET /api/coupons/me?page=0` | [票券](docs/我的優惠券.md)自正式發放起生效 7 天 |
| 查詢商品 | `GET /api/products` | 取得上架商品及售價 |
| 結帳 | `POST /api/orders` | 帶上 `Idempotency-Key`，詳見[結帳與核銷](docs/結帳與核銷.md) |

## 測試與建置

| 項目 | 執行目錄 | 指令 |
| --- | --- | --- |
| 後端與架構測試（Java 25） | `backend` | `./mvnw verify` |
| Redis 整合測試（需 Docker） | `backend` | `./mvnw -Dtest=ActivityStockIT,ClaimStockIT test` |
| 前端（Node 24） | `frontend` | `npm ci` → `npm test` → `npm run build` |
| 跨服務整合驗證（需 Docker Compose、Python 3、curl、OpenSSL） | 專案根目錄 | `bash scripts/verify-phase1.sh` |

GitHub Actions 使用同一支整合腳本。腳本自動分配本機連接埠，使用獨立 Compose 專案與暫存資料卷，建置前後端映像、執行單測、檢查首頁、API 與 Flyway V1 成功紀錄，重啟後端後再確認就緒與遷移紀錄。結束時移除本次測試的容器與資料卷。Flyway 歷史表固定在 `public`，業務資料表使用 `coupon` schema。

## 壓測

壓測腳本會建立獨立的 Compose 專案，預設啟動兩個後端副本，無須先執行下方的 Kubernetes 部署。

在有 Docker Compose、curl、jq、Python 3 與 OpenSSL 的環境執行 `bash scripts/load-test.sh`，預設讓 40 個帳號競爭 10 張券，並核對正式發券、兩邊庫存與佇列。

```bash
# 300 個帳號競爭 10 張券
LOAD_ACCOUNTS=300 bash scripts/load-test.sh

# 每秒 5 筆、持續 60 秒，預設 330 張庫存
LOAD_RATE=5 LOAD_SECONDS=60 bash scripts/load-test.sh
```

持續發券模式每筆請求使用不同帳號，帳號數由速率乘以秒數決定。庫存須大於該數量，預設多留 30 張。腳本會記錄 PostgreSQL 活躍連線、已發券筆數與 Redis Stream 長度的採樣，並在佇列清空後核對兩邊的剩餘庫存。

## Kubernetes 部署

這是選用的本機多副本展示。首次建立叢集時執行 `kind create cluster`，若專用叢集已在執行且 kubeconfig 仍可用，可略過該行。若 Compose 正在使用 8088，請先停止 Compose 或改用其他本機轉發埠。

使用 Docker、kind、kubectl 與 Python 3 建立專用 kind 叢集。

```bash
export COUPON_KUBECONFIG="$PWD/.coupon-kind.local"
kind create cluster --name coupon-phase9 --kubeconfig "$COUPON_KUBECONFIG" --wait 120s
bash scripts/deploy-kind.sh
python3 scripts/check-kind.py
kubectl --kubeconfig "$COUPON_KUBECONFIG" --context kind-coupon-phase9 -n coupon port-forward service/web 8088:8080
```

按 Ctrl+C 只會停止連接埠轉發。kind 建立的 `coupon-phase9-control-plane` 容器仍會保留，`docker compose down` 也不會停止它。詳見[部署與壓測](docs/部署與壓測.md)。

## 延伸閱讀

- [後端分層與維護](docs/後端分層.md) · [JPA Entity 與 Repository](docs/JPA持久層選型.md)
- [開發計畫](docs/開發計畫.md) · [測試與開發紀錄](docs/log.md)

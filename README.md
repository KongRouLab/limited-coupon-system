# 限量優惠券系統 Demo

Vue 與 Spring Boot 的本機展示專案。用 Redis Lua 原子預扣庫存，經 RabbitMQ 非同步發券，再由 PostgreSQL 唯一約束防止同一帳號重複領券。結帳時，核銷與建單共用一筆交易。

[面試 Demo](#面試-demo-快速開始) · [本機啟動](#本機啟動) · [管理後台](#管理後台) · [API 速查](#api-速查) · [測試與建置](#測試與建置) · [即時壓測 Demo](#即時壓測-demo) · [壓測](#壓測) · [Kubernetes 部署](#kubernetes-部署) · [專案 Wiki](docs/首頁.md)

## Demo 快速開始

要在同一個網站展示會員領券、管理後台、即時壓測與資料重置，請使用整合模式。先啟動 Docker，備妥 Node.js 24、Docker Compose、Python 3、curl、jq 和 OpenSSL，在專案根目錄執行以下指令。

```sh
bash scripts/start-demo.sh
```

等終端機顯示 [http://127.0.0.1:8088/](http://127.0.0.1:8088/) 後即可登入。**保留這個終端機，無須先執行其他啟動指令。** 壓測環境會在背景準備 300 個帳號，請預留幾分鐘。

| 順序 | 視窗與角色 | 操作與預期結果 |
| --- | --- | --- |
| 1 | 一般視窗 · 管理員 | 首次使用先另開終端機執行 `python3 scripts/create-admin.py`。登入後自動進入[活動管理](http://127.0.0.1:8088/admin/activities)，建立並發布一個已開始、面額 100 元的活動。 |
| 2 | 無痕視窗 · 會員 | 在同一個首頁註冊不同帳號，打開「活動」領券。等「排隊中」轉為「已領取」，到「我的優惠券」確認。 |
| 3 | 無痕視窗 · 會員 | 用這張券購買一件 80 元的方格筆記本，確認實付 0 元、票券已使用。 |
| 4 | 一般視窗 · 管理員 | 回活動管理重新整理，確認正式發券量與可領餘量。再到[壓力測試](http://127.0.0.1:8088/admin/demo)選擇情境，等待最終核對。 |

**下次展示**可直接發布新活動，同一會員就能再領。啟動腳本會保留一般站資料。若需要清空全部活動和訂單，請先閱讀[重置範圍與風險](#重置一般站-demo-資料)。

**結束展示**時先等壓測或重置完成，在啟動終端機按 Ctrl+C，停止本機 Runner 並清理隔離壓測環境。一般站容器仍在執行，網頁容器使用隨機本機埠。執行 `docker compose up -d` 可恢復一般站預設連接埠，或執行 `docker compose down` 停止一般站並保留資料卷。只停止 Docker 容器時，Runner 仍可能占用 8088。

只需一般領券與結帳可選下方的 [Compose 模式](#本機啟動)。兩種模式預設都使用 8088，請擇一啟動。實測範圍見[開發紀錄](docs/log.md#2026-12-28-面試-demo-整合回顧)。

## 本機啟動

此模式提供會員功能與活動、商品、操作紀錄管理，不會啟動壓測和重置所需的 Runner。以下指令在專案根目錄執行，使用 OpenSSL 產生密碼、curl 檢查服務。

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

在專案根目錄啟動本機 Compose 後執行 `python3 scripts/create-admin.py`，依提示輸入新帳號與密碼。一般 Compose 模式若自訂 `WEB_PORT`，請將同一連接埠匯出為環境變數。整合模式請使用預設的 8088。指令先註冊專用帳號，再依登入取得的 UUID 在本機資料庫授權。已註冊信箱會被拒絕。使用該帳號登入後會自動進入管理後台。

| 操作 | 會員 `MEMBER` | 管理員 `ADMIN` |
| --- | --- | --- |
| 登入後首頁 | 活動、我的優惠券、結帳 | 管理後台 |
| 讀取已發布活動清單與明細 | 可以 | 可以 |
| 領券、查個人領券進度、查我的優惠券、結帳 | 可以 | 禁止 |
| 管理活動與商品、查看操作紀錄 | 禁止 | 可以 |
| 啟動壓測、重置一般站 | 禁止 | 僅整合模式 |

後端會在受限操作時核對目前角色。角色異動後，已開啟的頁面請重新整理。登入後即使直接呼叫 API，角色不符也會被拒絕。領券先經 Redis 限流，超過上限會先收到 429。

- `/admin/activities` 可編輯草稿，發布後規則固定。資料庫正式發券量依總量減資料庫餘量計算，Redis 顯示預扣後餘量，未初始化時顯示未知。
- `/admin/products` 支援名稱、SKU 和狀態篩選。新商品預設下架，可重新上架。舊版 API 呼叫者省略 `expectedUnitPriceTwd` 時沿用結帳當下的價格。
- `/admin/actions` 顯示活動和商品的異動時間、操作帳號與目標。管理 API 每次都從資料庫核對角色。

### 停止服務

一般 Compose 模式在專案根目錄執行 `docker compose down`，保留資料卷。整合模式請依[結束展示步驟](#面試-demo-快速開始)先停止 Runner。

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
| Runner、帳號預熱與重置保護 | 專案根目錄 | `node --test scripts/demo.test.mjs`、`python3 scripts/test_demo_accounts.py`、`python3 scripts/test_reset_demo.py` |
| 跨服務整合驗證（需 Docker Compose、Python 3、curl、OpenSSL） | 專案根目錄 | `bash scripts/verify-phase1.sh` |

GitHub Actions 使用同一支整合腳本。腳本自動分配本機連接埠，使用獨立 Compose 專案與暫存資料卷，建置前後端映像、執行單測、檢查首頁、API 與 Flyway V1 成功紀錄，重啟後端後再確認就緒與遷移紀錄。結束時移除本次測試的容器與資料卷。Flyway 歷史表固定在 `public`，業務資料表使用 `coupon` schema。

## 即時壓測 Demo

依[快速開始](#面試-demo-快速開始)啟動後，到管理後台的「壓力測試」。等待「預熱完成，可開始壓測」，選情境並按「開始壓測」。每輪使用新的活動 ID，重用隔離環境的兩個後端副本和測試帳號，按需續期。結果保留至下一輪或停止 Runner。

| 情境 | 首送 | 同鍵重送 | 預期正式發券 | 預期餘量 |
| --- | ---: | ---: | ---: | ---: |
| 40 人搶 10 張 | 40 | 40 | 10 | 0 |
| 300 人搶 10 張 | 300 | 40 | 10 | 0 |
| 同帳號重送 4 次 | 1 | 4 | 1 | 0 |
| 每秒 5 人 × 60 秒，庫存 330 張 | 300 | 0 | 300 | 30 |

表中是驗收目標。前三個情境每筆受理都會同鍵並行重送 4 次。同一事件只能發一張券，因此 40 人搶券即使有 80 次 HTTP 請求，正式發券仍應只有 10 張。壓測結果不會寫入一般站的活動或會員帳戶。

本機 Node Runner 監聽 127.0.0.1:8088，轉送一般網站流量至 Nginx。啟動壓測的管理請求與 SSE 連線均由一般站的 `/api/me` 核對管理員角色，串流每 30 秒重新授權。僅接受固定情境，一次一輪。測試憑證存於私有暫存目錄，不會送給瀏覽器。若前輪死信仍在隔離佇列內，後續核對也會失敗，請先檢查 Runner 終端機。

- 首送指標不含重送。P95、P99 取 k6 首送耗時，平均 RPS 以首送數除以首筆估計起點到最後回應的時間。副本統計來自 QUEUED 日誌，包含重送。
- Redis 與資料庫依序採樣，短尖峰可能只看到起終點。RabbitMQ 合計發券與死信佇列，最終核對另檢查 Stream 消費組。通過需 k6、發券、庫存、佇列與腳本退出狀態均符合預期。

### 重置一般站 Demo 資料

限上方整合模式。預熱及壓測結束後，管理員進入「管理後台 → 重置 Demo」，按「重置 Demo 資料」，輸入 `RESET` 再選「確定刪除並重建」。請先結束其他操作。**這會永久刪除一般站的全部活動（含草稿）、優惠券、訂單及明細**，保留帳號、商品和操作紀錄。另建一個面額 100 元、限量 10 張、開放領取 1 小時的活動。隔離壓測站不變，啟動時不會自動重置。

重置期間一般站會暫停服務。若 Redis 事件尚未處理、領券記錄筆數與發券筆數不符，或 RabbitMQ 發券與死信佇列尚未清空，會中止並嘗試恢復後端。資料庫交易提交後才清除舊活動 UUID 對應的 Redis 鍵。恢復服務後，Runner 會以管理員身分讀取新活動明細，透過原有初始化流程確認 Redis 餘量。若提示庫存尚未確認，請在無痕視窗以會員帳號開啟「活動」，再回管理員視窗重新整理活動管理，勿再次重置。若出現部分完成或連線中斷，先查「操作紀錄」和啟動終端機，避免再次刪除新資料。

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

這是選用的本機多副本展示。首次建立叢集時執行 `kind create cluster`，若專用叢集已在執行且 kubeconfig 仍可用，可略過該行。若 8088 已由 Compose 或 Runner 使用，請先停止對應服務或改用其他本機轉發埠。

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

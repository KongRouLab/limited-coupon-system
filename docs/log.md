# 開發紀錄

[開發計畫](開發計畫.md)

## 2026-12-22 階段 0 規劃

- 目標：將技術清單拆成可驗收的開發階段，保留日後整理 Wiki 的依據。
- 變更：更新 AGENTS.md，建立開發計畫、本紀錄及 docs/reviewer.md。
- 已確認：主代理執行開發，每階段測試、獨立審查並回報，重要決策先詢問使用者。
- 待確認：架構、GitHub 目標與交付方式。
- 單元測試：不適用。目前只有文件與設定，尚無應用程式或測試框架。
- 靜態檢查：Python pathlib 與 re 核對 5 個相對連結及階段 0 至 10 的順序，均通過。
- 審查：獨立 reviewer 未發現重大問題，已依建議補上狀態與結果。工作區限制建立 .codex 目錄，改由主代理每階段啟動子代理並指定讀取 docs/reviewer.md。
- 狀態：階段 0 文件規劃完成。尚未驗證 Obsidian 顯示，尚未推送。下一步為確認架構與交付方式後建立骨架。

## 後續階段紀錄格式

在本節前依時間追加，保留先前結果。

- 日期、階段、狀態、目標與驗收條件
- 完成內容、相關檔案、需求摘要與 AI 方案修正
- 決策、使用者確認結果、理由與取捨
- 測試環境、指令、通過／失敗／跳過數及其他驗證證據
- Reviewer 發現、修正、複審與剩餘風險
- 提交或 PR 連結、待決事項與下一步

## 2026-12-22 階段 1 基礎建設（進行中）

- 依使用者同意繼續，採推薦的模組化單體、Vue 3 + TypeScript、私有 monorepo、階段確認制與教學型 Wiki。
- 驗收目標：前後端單測及建置、PostgreSQL 空庫遷移、本機啟動、CI 與 PR。
- 變更：新增 backend、frontend、compose.yml、GitHub Actions、README。Vue 首頁透過 Nginx 呼叫 /api/ready，檢查 V1 建立的 coupon schema。
- 正式驗證受阻：本機 JDK 26，未快取 Spring Boot 4.2.1。Maven Central 和 npm DNS 解析失敗。npm install 無法產生鎖檔，npm test、npm run build 缺少 Vitest、vue-tsc，兩個前端案例均未執行。
- 離線補充驗證：在 backend 以 sed 's/4.2.1/4.2.0/' pom.xml > offline.local 產生暫存 POM，執行 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local -f offline.local -Dmaven-jar-plugin.version=3.4.2 package。預設打包外掛缺依賴，改用快取版後 3 通過、0 失敗、0 跳過，打包成功。已移除暫存 POM。正式版本未變更。
- Docker Compose config -q 通過，Docker daemon 無法連線。離線 JAR 啟動至 Flyway 連線遭環境拒絕，未驗證遷移、瀏覽器及重啟。
- 審查：角色與 schema 同名可能使重啟後遷移歷史表位置改變。已固定 public 並加入 CI 重啟檢查，重跑離線測試及打包通過，獨立 reviewer 複審通過。
- 已建立 [私有專案](https://github.com/KongRouLab/High-Concurrency-System)。本機 .git 寫入受限，GitHub 連接器讀取 main 回傳 404。待完成遠端交付及正式驗證後再結案。

### 前端依賴安裝後複驗

- 使用者完成安裝並產生 package-lock.json，Docker 建置與 README 改用 npm ci。
- frontend 執行 npm test，Vitest 3.2.7 通過 2、失敗 0、跳過 0。涵蓋連線失敗後重試及服務未就緒。Axios 使用模擬回應。
- npm run build 通過 vue-tsc 型別檢查與 Vite 7.3.8 正式建置。npm run dev -- --host 127.0.0.1 因 listen EPERM 無法監聽 5173，尚未驗證瀏覽器與實際後端連線。
- npm ci --dry-run --offline --ignore-scripts 解析通過。Reviewer 複審鎖檔、Dockerfile 和 README，未發現阻斷問題。Docker 尚未連線，後端 4.2.1 仍缺快取，GitHub 讀取 main 仍回傳 404。

### 乾淨安裝與整合驗證腳本

- 在空白暫存目錄複製前端原始碼與鎖檔，npm ci --offline --no-audit --no-fund 安裝 201 個套件，npm test 通過 2、失敗 0、跳過 0，npm run build 成功。npm 提示測試工具間接依賴 glob 13.0.7 及 whatwg-encoding 已棄用，尚未執行線上稽核。
- GitHub Actions 與本機共用 [驗證腳本](../scripts/verify-phase1.sh)。Reviewer 建議避免與展示環境的 8088 埠衝突，已改用動態埠與獨立測試資料卷。
- bash -n、docker compose config 通過。以模擬 Docker 與 HTTP 回應檢查 V1 成功紀錄為 1、0、2 筆時的結果與清理流程，3 個情境均符合預期。
- bash scripts/verify-phase1.sh 在 docker info 遭 socket 權限拒絕，未實際啟動容器。Maven Central DNS 解析仍失敗，GitHub 讀取 main 回傳 404。Phase 1 尚待驗收。

### Phase 1 正式環境設定驗證

- 權限調整後執行 bash scripts/verify-phase1.sh，回傳 0。Docker 以 Java 25、Spring Boot 4.2.1 和 Node 24 建置前後端映像，建置流程包含後端 3 項及前端 2 項單測，兩個建置均通過。
- PostgreSQL 19 空庫啟動成功，經 Nginx 取得首頁與 /api/ready 回應。保留資料卷重啟後端前後均查得 V1 成功紀錄 1 筆。測試容器、網路與資料卷均已清除。HTTP 檢查未涵蓋瀏覽器畫面。
- 已讀取 GitHub main，交付分支為 feature/phase-1-foundation。遠端 CI 結果以 PR 檢查為準。

### Phase 1 結案

- Push 和 PR 的 GitHub Actions 均通過。經使用者同意，[PR #1](https://github.com/KongRouLab/High-Concurrency-System/pull/1) 已合併至 main（fbd6784）。

## 2026-12-22 階段 2 身分驗證（進行中）

- 分支 feature/phase-2-auth。驗收目標為註冊、登入、JWT 驗證、續期、登出、未授權拒絕與帳號隔離。
- 本機 Maven 快取已具備所需依賴。backend 執行 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test，連線池設定 3 項、Argon2id 密碼驗證與隨機鹽值 2 項，共 5 通過、0 失敗、0 跳過。
- 使用者選定 AA。Email + 密碼，暫不寄驗證信。Access JWT 15 分鐘，HttpOnly Refresh Cookie 7 天，每次續期輪替。登出撤銷續期，已簽發的 JWT 保留至到期。
- Reviewer 發現舊方案以輪替前的雜湊登出會漏掉新憑證。已改為同一次登入沿用穩定識別碼，詳見 [登出與續期的競態條件](登出與續期的競態條件.md)。
- 首輪 Docker 測試：後端 8 項通過。短密碼註冊預期 400，卻收到 401。Spring Security 攔截了錯誤轉送，已允許內部 ERROR dispatch，直接存取受保護 API 仍需 JWT。
- 實作：V2 新增帳號和登入工作階段，密碼採 Argon2id，資料庫僅存續期憑證雜湊。新增註冊、登入、續期、登出與 /api/me。預設新密碼至少 15 字元，Email 不分大小寫。每次續期重算 7 天。
- ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test 通過 8、失敗 0、跳過 0。修正後 bash scripts/verify-phase1.sh 兩次成功，含真實 PostgreSQL 19、HTTP 400/401/409、跨帳號隔離、並行續期只有一次成功、舊 Cookie 登出後新憑證不能續期、既有 JWT 仍可用。第二次加測另一裝置續期不受影響及無效 JWT 遭拒。重啟驗證通過。
- Reviewer 已複審修正及筆記，未發現阻斷問題。登入 UI 和前端自動續期留至階段 8。遠端 CI 與 PR 見 feature/phase-2-auth。

### Phase 2 持久層重構

- 使用者選定 A。全部採 JPA Entity 與 Spring Data Repository，特殊查詢才使用 Native SQL。驗收包含既有 API、並行註冊、續期與登出、Flyway 結構驗證。
- [JPA 持久層選型](JPA持久層選型.md)：新增 Account、RefreshSession 與兩個 Repository。續期由條件 UPDATE 改成交易內悲觀寫入鎖與 dirty checking。登出以 JPQL 刪除。僅就緒檢查保留 PostgreSQL 原生查詢。V1、V2 不變。
- Maven 補齊 4.2.1 JPA 依賴後，以 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test 複驗，後端 10 通過、0 失敗、0 跳過。新增精確到期邊界與輪替重算七天測試。npm test 前端 2 通過、0 失敗、0 跳過，npm run build 成功。
- bash scripts/verify-phase1.sh 通過。Docker 後端 10 項通過，PostgreSQL 實測並行註冊、並行續期、登出、裝置隔離與後端重啟均成功。獨立 Reviewer 靜態審查未發現阻斷問題。更新 [PR #2](https://github.com/KongRouLab/High-Concurrency-System/pull/2)，等待合併決策。

### Phase 2 結案

- JPA 版 b5bcf9f 的 push 及 PR CI 均通過。經使用者確認，[PR #2](https://github.com/KongRouLab/High-Concurrency-System/pull/2) 已合併到 main（9400f6d）。

## 2026-12-22 階段 3 優惠券活動（進行中）

- 分支 feature/phase-3-activity。目標為活動查詢、起訖判斷與 Redis 庫存初始化。驗收涵蓋時間邊界、無效數量、多次初始化不得覆寫扣減後的庫存。
- 依既定技術清單加入 Spring Data Redis、Compose Redis 8.12 與 AOF，僅在內部網路提供服務。ActivityStock 使用 SET NX，既有數量即使為 0 也不覆蓋。此操作只能保護仍存在的鍵，不足以判定鍵消失後是否應重建。
- backend 執行 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test，17 通過、0 失敗、0 跳過。./mvnw -o -Dtest=ActivityStockIT test 使用 Testcontainers Redis 8.12，1 通過、0 失敗、0 跳過。初始 10 張，扣到 7 張及 0 張後再次初始化，數量均保持不變。已加入 CI 步驟，尚未推送。
- 待確認活動查詢權限、庫存遺失處理範圍、時間邊界與面額單位。尚未接上活動 API，不可將 SET NX 單獨作為遺失庫存的恢復機制。
- 新增 Redis 後執行 bash scripts/verify-phase1.sh 回傳 0，既有登入流程、資料庫遷移及重啟回歸通過。獨立 Reviewer 已核對 Redis 元件、Compose、CI 與測試，未發現阻斷問題。
- 使用者確認三項規則：登入後查詢、庫存遺失只暫停該活動並等待對帳、UTC 開始含結束不含，面額以新台幣整元表示。
- 完成 V3、CouponActivity、ActivityRepository、登入後的清單與明細 API。首次查詢時以 PostgreSQL 列鎖協調初始化，發現遺失或異常庫存時持久化 PAUSED。見 [活動庫存初始化](活動庫存初始化.md)。
- Reviewer 指出單鍵型別錯誤可能使整頁失敗，並建議釐清售罄語意。已改為 MGET 批次讀取與 stockKnown，Redis 通訊異常回 503。複審通過。
- 最終 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test 通過 20、失敗 0、跳過 0。./mvnw -o -Dtest=ActivityStockIT test 通過 1、失敗 0、跳過 0。bash scripts/verify-phase1.sh 通過，含四個並行首次查詢、未授權拒絕、有效期間、售罄、錯誤鍵型別、遺失後暫停與重啟驗證。未實測 Redis 全面斷線或實際領券。

### Java 型別宣告

- 採方案 A，正式程式與測試一律明確宣告區域變數型別。已更新 AGENTS.md。
- Maven 離線單元測試 20 項通過，0 失敗、0 跳過。Java 原始碼已無 var，git diff --check 通過。

## Phase 4 領券預扣（進行中）

- 驗收目標為庫存不超發、同帳號同活動只預扣一次、同鍵重送可識別原請求，每筆成功預扣都有待發券事件。Phase 5 負責正式發券。
- 新增 ClaimRequest，從已驗證的 JWT subject 取得帳號，驗證 Idempotency-Key 的格式與長度。
- 執行 ./mvnw -o -Daether.syncContext.named.factory=rwlock-local test，23 項通過、0 失敗、0 跳過。待確認 Redis 事件結構及限流範圍後接上領券 API 與並行測試。
- 使用者確認每活動一條 Redis Stream，以及每帳號每活動每 10 秒最多 5 次，可設定。已接上受 JWT 保護的領券 API。
- Reviewer 發現刪除 Stream 事件後仍可能回傳舊的受理結果。已增加事件數量與重送事件存在性檢查，發現異常時暫停活動。設計與 Phase 5 契約見 [領券預扣](領券預扣.md)。
- Docker Compose 的 ./mvnw package 通過 26 項後端單元測試，0 失敗、0 跳過。bash scripts/verify-phase1.sh 通過，包含 HTTP 202/400/401/409/429、重送、事件數與先前階段回歸。
- backend 執行 ./mvnw -o -Dtest=ActivityStockIT,ClaimStockIT test，7 項通過、0 失敗、0 跳過。20 帳號競爭 3 張，3 次受理、17 次售罄、剩 0 張、3 筆事件。同鍵並行只建立一筆，刪除事件後拒絕重送和新請求。Reviewer 複審通過。

### Java 型別與繁體中文註解

- 將先前的型別調整一併提交。Java、Redis Lua 與整合腳本的說明性英文註解已改成繁體中文，並補充列鎖、Cookie 續期、庫存初始化、限流及 Lua 寫入失敗的處理原因。
- 後端單元測試 26 項通過，0 失敗、0 跳過。Python 語法與 git diff --check 通過，Reviewer 複審未發現阻斷問題。

## Phase 5 非同步發券

- 使用者確認 PR #4 通過 CI 後合併，已合併至 main（4a0bfbd）。對帳只回報差異，暫停中的活動須經人工核對才能恢復。專案改為沿用同一位 Reviewer，歷次結論見 [審查交接](reviewer.md)。
- 目標為 Redis Stream 可靠轉送、RabbitMQ 消費後發券、並行及重投不重複扣庫存，並提供本人結果查詢及人工對帳。使用 RabbitMQ 4.4.1 與 PostgreSQL V4。Spring Boot 4.2.1 的 RabbitMQ 專用 starter 與一般 AMQP starter 不同，已改用專用 starter。
- Reviewer 指出畸形事件可能使同批合法事件延遲，已單筆隔離並保留 pending。重投測試會等待 RabbitMQ 待處理與未確認數均歸零，另查死信佇列。複審沒有阻斷問題。死信仍可能顯示 QUEUED，對帳只核對數量，維運限制見 [非同步發券](非同步發券.md)。
- 後端本機單測初次遇到 Mockito 動態載入受限，測試改採介面代理後，./mvnw -o -Daether.syncContext.named.factory=rwlock-local test 通過 29、失敗 0、跳過 0。bash scripts/verify-phase1.sh 最終回傳 0，含 Docker 內 29 項單測、四階段回歸、正式發券、重投不重扣、RabbitMQ 停機恢復、數量對帳與重啟。未實測死信人工重送。

## Phase 6 我的優惠券（進行中）

- 使用者要求持續開發，直到明確要求暫停。重要業務決策仍依專案指引確認。
- 驗收目標涵蓋查詢本人優惠券、到期邊界、排程不得覆寫已使用狀態和前階段發券回歸。已開始新增本人清單、分頁與到期狀態判斷。待確認票券有效期後，再加入 Flyway 移轉與發券時的到期日設定。
- 使用者確認優惠券效期採正式發券起算七天。V5 一次回填既有券並新增到期與清單索引。使用者要求本機各階段完成前保留所有 PR，完成後再確認合併。Phase 6 先從已通過 CI 的 Phase 5 分支交付。
- 票券清單的介面投影在實際有資料時回 500，已改用明確型別的 CouponSummary 建構子投影。分頁測試補 21 張資料後，活動重啟檢查也改為直接查 fixture ID，避免依賴第一頁。
- 最終 Docker 建置含 35 項後端單測，0 失敗、0 跳過。bash scripts/verify-phase1.sh 成功，含跨階段回歸、V5 回填、七天效期、帳號隔離、20+1 分頁及排程重跑保留 USED。獨立 Reviewer 已複審。

## Phase 7 結帳與核銷

- 使用者確認商品由 PostgreSQL 提供，優惠券整張核銷，折抵最低至零元。V6 新增商品與訂單，結帳使用伺服器讀價，建單與核銷共用交易。
- Reviewer 審查未發現阻斷問題。整合測試發現初次回應與重送的訂單時間精度不一致，已將初次建單時間對齊 PostgreSQL 的微秒精度。
- 後端單元測試 40 項通過，0 失敗、0 跳過。bash scripts/verify-phase1.sh 通過，涵蓋商品讀價、同券並行核銷、同鍵重送、建單失敗回滾與前階段回歸。
- 使用者要求本機提交 Phase 7，暫停 Phase 8。Phase 8 草稿留在暫存目錄。

## Phase 8 Vue 前端整合（進行中）

- 使用者確認恢復開發。驗收涵蓋註冊登入、續期、活動倒數與領券結果、本人票券、商品與結帳。前端沿用既有 Vue、Vite、Axios 與部署架構。
- 完成 Vue 登入、註冊、單次共享續期、活動倒數、領券排隊與成功狀態、我的優惠券、商品及結帳。原就緒頁保留在 /health。
- Reviewer 發現切換頁面會遺失結帳冪等鍵，以及較晚的成功回應可能移除下一次結帳的鍵。改按帳號與購物內容在 sessionStorage 保存未確認的鍵，成功時比對原鍵才清除。獨立 Reviewer 複審通過。
- frontend 執行 npm test，8 項通過、0 失敗、0 跳過；npm run build 通過。Docker 測試環境以 Firefox 實際操作註冊登入、領券排隊轉已領取、本人券、折抵到零元、核銷後已使用、重新整理恢復登入與登出。未測其他瀏覽器及多分頁同時續期。

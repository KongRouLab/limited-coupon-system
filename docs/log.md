# 開發紀錄

[開發計畫](開發計畫.md) · [最新 Demo 變更與驗證](#2026-12-28-面試-demo-整合回顧) · [啟動與操作](../README.md#面試-demo-快速開始)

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

## Phase 8 Vue 前端整合

- 使用者確認恢復開發。驗收涵蓋註冊登入、續期、活動倒數與領券結果、本人票券、商品與結帳。前端沿用既有 Vue、Vite、Axios 與部署架構。
- 完成 Vue 登入、註冊、單次共享續期、活動倒數、領券排隊與成功狀態、我的優惠券、商品及結帳。原就緒頁保留在 /health。
- Reviewer 發現切換頁面會遺失結帳冪等鍵，以及較晚的成功回應可能移除下一次結帳的鍵。改按帳號與購物內容在 sessionStorage 保存未確認的鍵，成功時比對原鍵才清除。獨立 Reviewer 複審通過。
- frontend 執行 npm test，8 項通過、0 失敗、0 跳過；npm run build 通過。Docker 測試環境以 Firefox 實際操作註冊登入、領券排隊轉已領取、本人券、折抵到零元、核銷後已使用、重新整理恢復登入與登出。未測其他瀏覽器及多分頁同時續期。

- 本機提交 `32ff7a3`。階段 9–10 透過相依分支延續，PR 等使用者確認後合併。

## Phase 9 部署、可觀測性與壓測

- 目標為本機雙副本受理、正式發券與對帳一致，並可透過請求識別碼查到非同步消費。使用者確認建立專用 `coupon-phase9` kind 叢集。
- Actuator 管理埠 8081 提供探針與結果計數。ECS 日誌的 trace ID 從 HTTP 傳入 Redis Stream 與 RabbitMQ，保留舊事件的相容路徑。
- Reviewer 指出串行重送、資料庫基準混入註冊登入，以及未等待佇列清空。修正後使用 k6 批次並行重送、準備完帳號才採樣，並檢查 Redis 與 RabbitMQ 在途狀態。初跑遇到副本啟動時 502，改待所有副本就緒後才送流量。
- `bash scripts/load-test.sh` 通過。雙副本 40 帳號、10 張券，首次請求 10 筆受理、30 筆售罄。40 次並行重送均取得原事件。80 項檢查通過，p95 1.83 秒。正式發券 10 張且分屬 10 個帳號，Redis 與資料庫餘量皆 0，佇列清空。資料庫採樣與限制見 [部署與壓測](部署與壓測.md)。
- 後端 Maven `test` 通過 40、失敗 0、跳過 0，`-Dtest=ActivityStockIT,ClaimStockIT test` 通過 7、失敗 0、跳過 0。前端 `npm test` 通過 8、失敗 0、跳過 0，`npm run build` 成功。`bash scripts/verify-phase1.sh` 通過，含跨階段回歸、匿名監控拒絕、探針與 trace 串接。
- `bash scripts/deploy-kind.sh` 複跑成功，backend 2/2、web 1/1，三個 PVC 維持 Bound。 `python3 scripts/check-kind.py` 通過，兩個 Pod 同時請求只發 1 張，Redis 與 PostgreSQL 餘量皆 0。常駐 UID 分別為後端 10001、前端 101、三個依賴 999。官方相依映像入口使用自身啟動流程。
- 現有審查代理無法沿用時由接任 Reviewer 讀取審查交接並複審，原三項問題均已修正。管理端點保留在內部網路，指標須有有效應用 JWT。未測長時間壓測或跨節點高可用。

## Phase 10 本機展示與交付

- 目標為可重現的展示步驟、串接模組與驗證證據的 Obsidian Wiki，以及依階段送審。README 補上展示資料與註冊到結帳流程，Wiki 從 [首頁](首頁.md) 串起架構、模組、部署、測試和開發歷程。
- 獨立 Compose 空庫回歸通過。kind 重部署後，`python3 scripts/check-kind.py` 使用新帳號跑完登入、雙 Pod 同鍵領券、本人票券、80 元商品折抵至 0 元以及核銷後 USED。本次以 HTTP 驗證，Firefox 實測證據沿用階段 8 的紀錄。
- 本階段全套單測隨階段 9 一併執行。Maven 40 項、Vitest 8 項、Testcontainers Redis 7 項通過，失敗和跳過均為 0，前端正式建置成功。
- Reviewer 複審重部署與結帳斷言。以 `git check-ignore -v .coupon-kind.local` 確認既有 `*.local` 規則會忽略本機 kubeconfig。未開啟 Obsidian 實測畫面。
- 使用者確認 Wiki 留本機，GitHub 按階段開相依 PR。既有 [PR #5](https://github.com/KongRouLab/High-Concurrency-System/pull/5) 保留，依序新增 [PR #6](https://github.com/KongRouLab/High-Concurrency-System/pull/6)、[PR #7](https://github.com/KongRouLab/High-Concurrency-System/pull/7)、[PR #8](https://github.com/KongRouLab/High-Concurrency-System/pull/8)、[PR #9](https://github.com/KongRouLab/High-Concurrency-System/pull/9)、[PR #10](https://github.com/KongRouLab/High-Concurrency-System/pull/10)。合併待使用者確認。
- PR #6–#10 的 GitHub Actions `pull_request` 驗證均成功。最後核對 65 個 Markdown 相對連結及 `git diff --check` 均通過。

## 壓測補測與架構頁更新

- 目標為量測 300 帳號的搶券尖峰與有庫存餘裕的固定速率發券。沿用既有 3 秒 p95 門檻，延遲超標時仍完成佇列及庫存對帳並保留 k6 退出碼。
- 首輪 300 帳號測試與 kind 共用 Docker 資源，k6 的 340 項功能檢查通過，首次領券 p95 為 4.23 秒。舊腳本於門檻失敗後提前結束，這一輪未完成跨儲存對帳。
- 停止 kind 後以 `LOAD_ACCOUNTS=300 bash scripts/load-test.sh` 重跑。Docker 為 Linux/aarch64、8 vCPU、約 3.82 GiB，使用 2 個後端副本、10 張庫存。300 筆首次請求有 10 筆受理、290 筆售罄，40 筆並行重送均取得原事件。340 項 k6 檢查均通過。首次領券 p95 為 3.11 秒，p99 為 3.18 秒，超過門檻，k6 退出碼 99。
- 重跑後確認 10 張券分屬 10 個帳號、保留 10 筆 Stream 事件、Redis 和 PostgreSQL 餘量均為 0，主佇列與死信佇列清空。偵測 k6 結束至核對清空 2 秒。兩個後端分別記錄 31 與 19 筆 QUEUED，包含同鍵重送。
- PostgreSQL 尖峰前後累積快照為提交 1033 → 1437、tuple insert 1151 → 1170、tuple update 52 → 55、區塊讀取 531 → 536、快取命中 26526 → 32240。差值包含背景交易及統計延遲。
- 持續測試首輪發現 k6 在結束邊界多排一輪，額外請求以缺少帳號憑證回 401。只對備妥帳號送出請求，並加入 HTTP 請求總數與失敗率門檻。Reviewer 核對兩模式的請求計數與保留事件、佇列清空指標。
- 修正後 `LOAD_RATE=5 bash scripts/load-test.sh` 回傳 0。60 秒內 300 筆受理、0 筆失敗，p95 237.58 毫秒、p99 393.08 毫秒。300 個帳號各收到一張，Redis 與 PostgreSQL 各剩 30 張。偵測 k6 結束至核對佇列清空 2 秒。
- 更新 README、架構頁及本機壓測筆記。Bash、k6 JavaScript 語法、無效參數、架構頁相對連結和 jsdom 互動驗證通過。這次改動集中在壓測和文件，後端與前端應用未修改。

## Phase 11 管理後台（本機驗證）

- 目標為會員與管理員權限隔離、活動草稿與發布、發券概況與操作紀錄，以及商品新增、查詢、編輯、上下架。
- 驗收涵蓋管理 API 拒絕未登入與會員、撤權即時生效、草稿不可領取、重複發布不改庫存、下架與改價在核銷前阻擋新結帳、舊訂單重送保留成交金額。
- 依確認的第一版方案沿用 Vue 與 Spring Boot。V7 將原有帳號設為會員、活動設為已發布、商品設為已上架。每筆管理請求重新查角色，公開註冊固定為會員。管理員建立方式見 [README](../README.md)。
- 活動草稿編輯與發布共用列鎖，發布不寫 Redis。商品下架保留訂單外鍵，結帳先處理重送，再按 SKU 鎖定商品比對價格與上架狀態。Vue 傳送預期單價，舊版請求省略時採資料庫單價。
- Reviewer 指出時間精度與登出期間續期競態，已將活動時間統一到微秒，等待登出並停用導覽。首次 Compose 驗證只查第一頁而漏掉舊日期活動，改逐頁依 UUID 核對，複審通過。
- 後端 ./mvnw -B test 通過 42 項，./mvnw -B -Dtest=ActivityStockIT,ClaimStockIT test 通過 7 項。前端 npm test 通過 9 項。三組均為 0 失敗、0 跳過。npm run build、bash scripts/verify-phase1.sh 重跑及 git diff --check 通過，測試容器和資料卷已清理，Docker Desktop 已關閉。
- Vue 驗證涵蓋 jsdom 元件及正式建置，尚未以真實瀏覽器跑後台流程或互動式建立管理員。Redis 中斷時活動管理清單會回 503。後續可補瀏覽器驗收。

### Phase 11 延伸提案｜管理員初始化與帳號管理（待決策）

目前公開註冊固定建立 `MEMBER`，維運人員透過 [本機腳本](../scripts/create-admin.py) 建立 `ADMIN`。希望日常新增管理員能直接在後台完成。

- 首次建立管理員可沿用腳本、由 Spring Boot 啟動時初始化，或提供受保護的首次安裝頁。
- 建議啟動時由 `ApplicationRunner` 透過環境變數或 Kubernetes Secret 取得初始憑證，建立首位 `SUPER_ADMIN`。後續由該角色在後台建立管理員、調整權限或停用帳號，`ADMIN` 負責商品、活動及查閱操作紀錄。
- 待確認首次初始化方式、是否採三角色、既有管理員如何銜接，以及管理帳號能否領券與結帳。
- 若採用此方案，須驗證多副本同時啟動只初始化一次、重新部署不覆寫密碼、並行停用或降權後仍保留至少一位有效的超級管理員，並記錄所有權限異動。

## R0–R8 維護性重構

依 [階段目標及驗收](開發計畫.md#維護性重構-r0r8) 開始。保留工作區既有後台功能，使用者已確認採模組內分層、Repository 作為 DAO、統一例外映射及 ArchUnit。本機驗證，尚不合併。
- R0：後端 Maven clean test 42 項、ActivityStockIT 與 ClaimStockIT 7 項全過，失敗、錯誤、跳過皆 0。Java 26 編譯目標 25。
- R1：協作、開發與審查文件補充分層責任及驗收條件，純文件無單元測試。
- R2：移出帳號查詢、就緒檢查與操作紀錄。帳號列鎖與操作紀錄寫入強制加入呼叫端交易。Maven 離線 clean test 42 全過，Reviewer 核對鎖順序及交易，無阻擋事項。
- R3：分離 product 與 checkout，改以商品快照與 CheckoutCommand 傳遞資料。Maven 離線 clean -Dtest=CheckoutTest test 4 全過。資料庫並行驗證留到 R8。
- R3 複核：Reviewer 確認鎖序與價格驗證，建議 R6 移出訂單 View。
- R4：拆分 activity、claim、coupon，修正 JPQL 投影完整名稱。Maven 離線 clean test 42 全過。Reviewer 指出活動實體跨模組可寫，排入 R6。
- R5：隔離查詢狀態、Redis 收據、訊息設定與排程入口。Maven 離線 clean -Dtest=ClaimStockIT,ActivityStockIT,CouponIssuerTest,CouponStatusTest test 16 全過，包含新增的真實 Redis 狀態查驗。
- R5 審查確認先發布成功再確認來源事件。依建議補畸形收據、錯誤型別及已發券優先的驗證。
- R6：業務例外集中映射，保留商品異動的 409 錯誤碼。Maven 離線 clean test 42 全過。依 Reviewer 建議拆出 View、LockedStock、ClaimWindow，JWT subject 改由 Controller 解析。ApiExceptionHandlerTest、ClaimStockIT、CouponIssuerTest、ClaimServiceTest 16 全過。
- R7：ArchUnit 1.4.1 僅為測試依賴。初次架構與請求測試 8 全過，但本機 JDK 26 的類別版本造成外部類別解析警告。改為只匯入編譯目標 25 的專案類別，保留直接依賴檢查。
- R7 複驗：架構與請求測試 8 全過，無 JDK 類別版本警告。Reviewer 提醒領券直接引用活動的 Redis 存取類別，因此鍵名集中至 ActivityKeys 並禁止跨模組引用 redis。
- R8 首輪：全套 Maven 58 項通過。隔離 Compose 首次啟動 RabbitMQ 讀取 Erlang cookie 遇到 eacces，API 測試尚未開始。映像入口以 gosu 切換使用者，健康檢查原本直接啟動診斷程序。為避免首次建立檔案的權限競態，診斷也採 rabbitmq 帳號。未改現有資料卷。
- R8 最終驗證：在 backend 執行 `./mvnw -B -o clean -Dtest='*Test,*IT' test`，44 項單元、5 項架構、9 項 Redis 整合共 58 項通過。本文各次通過的 Maven 測試失敗、錯誤與跳過皆 0，重跑不累計。
- 根目錄執行 `bash scripts/verify-phase1.sh` 第二輪結束碼 0。Java 25 映像建置的 49 項測試全過。Phase 1–7 與 11 的登入續期、活動、重複轉送、RabbitMQ 停機恢復、票券隔離與過期、同券並行核銷、訂單重送與回滾、管理操作及後端重啟均通過。腳本清理了本次測試容器、網路及資料卷。
- Reviewer 複核修正後的跨模組限制、健康檢查及分層文件，未發現阻擋事項。已核對 Markdown 相對路徑、Java package 路徑、原始檔搬移完整性與 git diff --check。未重新執行瀏覽器、Kubernetes 或 k6 壓測。後續新增功能依 [後端分層與維護](後端分層.md) 實作及審查。

## README 導覽整理

目標是讓首次使用者依序完成啟動、載入活動與結帳，再按需查找後台、API、測試及部署。驗收包含保留原有指令與連結、排除過時資訊及區分 Compose 與 kind 的生命週期。

調整 README 導覽與 API 速查表，移除後台尚未實作的舊說明。依 Reviewer 建議補列 curl 和 OpenSSL。純文件改動，單元測試不適用。4 段指令經 bash -n 驗證並與原有指令比對，7 個頁內錨點及專案文件 91 個相對路徑通過檢查。未啟動服務或執行部署。

## Logging L0–L7 驗收

- L0 核對原有 ECS、MDC、預扣與消費紀錄，制定欄位白名單。
- L1 驗證 HTTP 關聯、例外、耗時與敏感資料排除。
- L2 驗證身分結果與庫存初始化可追蹤。
- L3 驗證預扣、轉送、重試及提交順序。
- L4 驗證過期批次、核銷與回滾紀錄。
- L5 驗證後台稽核關聯與前端錯誤識別碼。
- L6 核對保存、容器輸出與負載影響。
- L7 檢查排查手冊、回歸結果與獨立審查。

### L0–L7 執行證據

- L0 原有 RequestTrace、ECS、Redis traceId、RabbitMQ header 與發券提交紀錄可沿用。新增[規範](Logging規範.md)，獨立審查通過。純文件階段無單元測試。
- L1–L2 將追蹤提前至 Security 前，使用路由樣板查身分結果，庫存狀態等交易結束才寫。測試涵蓋 401、403、例外傳遞、MDC 清除及敏感資料。
- L3–L4 追加轉送失敗關聯、消費重試與重複發券識別，補過期數量與結帳交易結果。Reviewer 指出回滾測試可能未捕捉 DEBUG，已強制驗證 rolled_back。backend 執行 ./mvnw -o '-Dtest=*Test,ActivityStockIT,ClaimStockIT' test 共 62 通過，0 失敗、0 跳過，含 Redis、ArchUnit 與重試耗盡。
- L5 以 audit.id 連結稽核，前端只列出狀態和合法追蹤碼。frontend 執行 npm test 共 10 通過，0 失敗、0 跳過，npm run build 通過。無頭 Chrome 以模擬 503 驗證 Console 有狀態與識別碼且無回應機密，未跑完整瀏覽器購物流程。
- L6 本機 local 檔案輪替與 Compose local driver 設定完成，實際容器輸出確認有 service.node.name。未實測跨日輪替及 kind。原雙副本基準建立帳號逾時。使用基準 296d876 與修改版各一份暫存副本，延長建帳等準備請求至 60 秒，使用快取 k6 映像與相同 JVM 參數 -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=2。linux/aarch64、8 CPU、約 3.8 GiB，LOAD_REPLICAS=1 LOAD_ACCOUNTS=20 bash scripts/load-test.sh。兩次均 20 VU、庫存 10、10 受理、10 售罄、40 同鍵重送、10 事件、10 人各一張、Redis 與 DB 餘量皆 0。含重送吞吐量 66.24 → 352.18 req/s，首次領券 P95 664.24 → 123.30 ms，P99 664.33 → 123.39 ms。DB commit/insert/update 計數快照差值 53/0/0 → 64/563/37，含背景工作且有統計延遲。單輪短測受冷啟動與環境影響，無法據此判斷效能提升或長時間負載成本。
- L7 新增[排查手冊](錯誤排查手冊.md)及 Wiki 入口。相對連結、git diff --check 與 bash -n scripts/verify-phase1.sh 通過。
- bash scripts/verify-phase1.sh 整套通過（1 通過、0 失敗、0 跳過），涵蓋 Phase 1–7、11，含中斷補送、並行核銷、回滾、重啟及實際 ECS 輸出與測試憑證排除。
- 同一位獨立 Reviewer 完成 L0 審查、L1–L6 審查及 L1–L7 複審。已核對轉送失敗關聯、消費重試、回滾斷言、稽核 ID、401 說明與腳本順序，無阻擋缺陷。

## 架構與面試導覽

目標是讓讀者能從請求追到資料提交，說明重試與對帳，並用既有壓測結果演練面試。驗收涵蓋頁內導覽、互動、文件連結與忽略規則。

架構頁補充預扣、訊息確認、中斷復原與結帳交易，另製作本機面試練習頁。兩頁路徑列入根目錄 .gitignore，既有架構頁仍受追蹤。獨立審查未發現阻擋問題，審查後依需求將忽略規則統一至 .gitignore。使用 git check-ignore --no-index 核對兩個路徑，git diff --check 與 HTML 連結檢查通過。無頭 Chrome 在 390、500、1280 px 下共 6 組檢查通過，0 失敗、0 跳過，涵蓋水平溢位、預扣重送、售罄、發券、重設、展開及抽題。純文件改動，單元測試不適用，未重跑壓測。

## 架構頁流程與預期錯誤處理

沿用本機 docs/architecture.html，補充註冊到核銷、錯誤搜尋與庫存對帳。驗收涵蓋連結、領券互動、409 搜尋及不同寬度。連結與 git diff --check 通過，無頭 Chrome 390、500、1280 px 共 3 組通過，0 失敗、0 跳過。純文件變更，單元測試不適用。獨立審查通過。架構頁已在索引標記刪除且被忽略，保留既有設定，新簽出環境將缺少此頁。

## 領券 Lua 參數可讀性

目標是讓讀者能從 ClaimStock 直接查到 Lua 的參數位置，保留傳入順序與值。限流與預扣呼叫逐行標示 KEYS、ARGV，已對照 claim-rate.lua 和 claim.lua。忽略註解與空白後比對 Java 原始碼一致，git diff --check 通過。僅排版及註解，未執行單元與整合測試。

獨立審查確認兩處呼叫共 14 個索引皆正確。

## 全專案可讀性檢查

目標是讓跨系統參數、條件與長呼叫容易逐行核對，保留資料格式與業務行為。驗收涵蓋後端測試、前端測試與建置、腳本檢查及獨立審查。

逐項標註 Redis Lua、RabbitMQ 訊息與 Argon2 參數，拆開活動查詢、結帳輸入及後台清單轉換，整理 Vue、測試、壓測和對帳腳本。首次前端測試未涵蓋 Dashboard，正式建置發現格式化後點擊事件的兩個敘述失去分隔。改用 toggleRegistration，新增 Dashboard.test.ts 驗證錯誤訊息與密碼欄位限制，另將新增活動草稿移至 createDraft。

- 後端 `./mvnw -o '-Dtest=*Test,*IT' test` 通過 58，失敗 0，跳過 0，含 9 個真實 Redis 測試。
- 前端 `npm test` 通過 10，失敗 0，跳過 0，`npm run build` 通過。使用 jsdom，未實測瀏覽器畫面。
- Python AST、bash -n、Node 模組語法與 git diff --check 通過。以模擬輸出核對 6 組庫存輸入及 4 組 jq 佇列資料，全部通過。未跑完整 Compose、k6 或 Kubernetes 測試。
- 獨立 Reviewer 核對 19 個 Lua 參數索引，複審確認前端事件修正及草稿預設值，無阻擋問題。

## 本機即時壓測 Demo

目標與驗收：以本機 Runner 啟動四種固定情境，SSE 推送真實請求、庫存、佇列、副本與核對結果。禁止重入及跨站啟動，只保留本次結果，既有 CLI 仍可獨立執行。

- 採方案 B。以 [本機 Runner](../frontend/demo.mjs) 提供 [Vue 頁面](../frontend/src/Demo.vue) 和 SSE。僅啟動既有隔離壓測腳本，業務後端無須取得 Docker 權限。首次啟動與操作見 [README](../README.md#即時壓測-demo)。
- 將首送與同鍵重送分開計算。Reviewer 初審發現 HTTP 狀態和業務結果可能不一致，已讓 k6 與頁面統一使用同一組判準。缺值採樣不再被誤認為零或讓欄位錯位，並按固定副本索引更新日誌筆數。複審無阻擋事項。
- 前端目錄 `npm test` 通過 12、失敗 0、跳過 0，`npm run build` 通過，Demo 動態載入檔約 501 kB，Vite 有大小警告。根目錄 `node --test scripts/demo.test.mjs` 通過 4、失敗 0、跳過 0，涵蓋四種情境的模擬結果、拒絕跨站和異常核對。Bash、k6 JavaScript 語法、git diff --check 通過。
- 本機 HTTP 實測 /demo 回傳 HTML，壓測期間第二次啟動收到 409。兩副本 Docker + k6 第一輪透過 SSE 確認 40 人搶 10 張，受理 10、售罄 30、同鍵重送 40 全通過，正式發券及唯一帳號各 10，兩邊庫存皆 0，佇列清空。首送 P95 約 2011 ms、P99 約 2051 ms。這輪含冷啟動約 4 分鐘，副本日誌為結束時統計，隨後改成定期採樣。
- 第二輪單帳號用兩副本實測，首送受理 1、同鍵重送 4、重送失敗 0，SSE 副本計數由 0/0 更新至 4/1。最後只有 1 個事件、1 張券、1 個領券帳號，兩邊庫存皆 0，佇列清空。兩輪隔離環境均已清理。
- HTTP 核對 10 個建置資源皆 200，跨站啟動 403，非公開路徑 404。瀏覽器工具無可用連線，尚未目視驗證。300 人尖峰及 60 秒持續模式本次僅以模擬事件驗證統計，未實跑。Docker 建置時 npm 回報 10 項依賴風險，未進行套件升級或風險歸因。

## 同站管理員壓測與預熱

目標與驗收：單一指令啟動一般網站與隔離測試環境，管理員從 /admin/demo 查看即時數據及啟動固定情境。預先準備 300 個測試帳號，重用環境，每輪新建活動。保留獨立 CLI。使用者自行實測搶券。

- [一鍵啟動](../scripts/start-demo.sh) 使用本機 Node 監聽 8088，將一般網站請求轉給隨機本機埠上的 Nginx。管理員才能接收 SSE 與啟動壓測，每次連線以一般站 /api/me 查詢角色，30 秒重連。原生 EventSource 無法附帶現有 Bearer 標頭，改由既有 authenticated 搭配串流讀取。
- 先前逐一註冊在約 210 人時逾時。改用 3 個工作執行緒預熱，於私有暫存目錄保存隔離測試工作階段，按需續期，活動與副本統計皆依新活動 ID 區分。操作與清理見 [README](../README.md#即時壓測-demo)。
- 前端 npm test 12 通過，node --test scripts/demo.test.mjs 4 通過，python3 scripts/test_demo_accounts.py 1 通過，均 0 失敗、0 跳過。Runner 測試因沙箱禁止監聽本機埠，取得權限後重跑通過。npm run build 通過，Vite 提示 Demo 分塊超過 500 kB。bash -n、node --check、git diff --check 通過。
- 實際執行 bash scripts/start-demo.sh，首頁、/admin/demo、/api/ready 回傳 200，未登入 SSE 回傳 401。預熱完成，隔離資料庫確認 300 個不同帳號，一般站資料庫該批帳號為 0。獨立 Reviewer 建議補帳號重用、續期測試及停止說明，已補。管理員授權與重用以模擬測試驗證，未登入真實管理員、未目視瀏覽器或執行新版搶券壓測，交由使用者實測。

## 手動重置一般站 Demo

驗收目標：管理員二次確認後才能重置一般站，保留帳號、商品及管理紀錄，清除舊活動、票券、訂單與對應 Redis 資料，建立新的展示活動。訊息未處理完不得重置，驗證只用隔離資料。

- [管理後台重置頁](../frontend/src/AdminReset.vue) 要求輸入 RESET 再確認。[Runner](../frontend/demo.mjs) 檢查來源、管理員與互斥狀態。[重置腳本](../scripts/reset-demo.py) 核對一般站入口與角色，暫停後端並檢查 Stream 及發券與死信佇列。在單筆交易內清除訂單（明細依外鍵連帶刪除）、票券、活動，建立 README 同規格的展示活動並寫入操作紀錄。提交後依舊 UUID 清 Redis，再恢復服務。Redis 清理與資料庫非同一交易，部分失敗會提示人工確認。
- 前端 npm test 13、node --test scripts/demo.test.mjs 4、python3 scripts/test_reset_demo.py 1，均通過，0 失敗、0 跳過。npm run build 通過，仍有分塊大小警告。git diff --check 通過。獨立 Reviewer 建議補空 Stream 仍有未確認事件、提交後失敗資訊和 409 提示，修正後複審無阻擋。
- 真實隔離 Compose 初次測試的事件已被轉送，未命中預期阻擋。改為停止後端後注入待處理事件，驗證重置被阻擋且筆數不變。處理完成後再次重置，最終回歸保留 3 個帳號、3 件商品及無關 Redis 鍵，活動剩 1、票券與訂單明細和訂單均為 0，操作紀錄增加 1，後端恢復就緒。測試環境已移除。未重置一般展示站，未目視驗證瀏覽器。

## 重置後初始化可領餘量

驗收目標：重置恢復服務後呼叫新活動明細，確認 Redis 庫存可讀才回報完成。初始化失敗必須區分資料已重建，不能重送刪除或用總量補值。

- 現場唯讀確認活動為 NEW，資料庫餘量 10、Redis 無庫存鍵。重置原先只建資料列，一般活動頁會觸發首次初始化，管理查詢只讀取 READY 庫存。改為重置腳本回傳新活動 UUID，Runner 在恢復服務後使用本次管理員身分查活動明細，交由既有 StockLifecycle 初始化，失敗時提示不要重置。
- 前端 npm test 14、node --test scripts/demo.test.mjs 4、python3 scripts/test_reset_demo.py 1 均通過，0 失敗、0 跳過。npm run build 通過（保留分塊大小警告），git diff --check 通過，Reviewer 無阻擋。另在全新隔離 Compose 註冊測試管理員，透過 Runner 重置後直接查管理活動 API 和 Redis 均為 10，已清理。未操作現場一般站資料或重新啟動現場服務，未目視瀏覽器。

## 管理員與會員權限分離

驗收目標：管理員登入自動進後台，可讀活動但不可領券、查個人票券與領券進度、結帳。會員流程及管理 API 限制保持正常，同一 JWT 應立即反映角色異動。

- Dashboard 登入或恢復工作階段取得 /api/me 後才開放會員介面，管理員直接轉後台。角色不明時可重試。SecurityConfig 以當下角色保護個人券與領券進度。領券通過 Redis 限流後多一次只查角色的 JPQL，先拒絕管理員再查活動與預扣；結帳直接讀取已鎖定帳號角色。管理員可讀活動明細，保留重置初始化流程。
- 後端 ./mvnw -o test 首次因本機 Maven 鎖檔權限受阻，取得權限後通過 54，前端 npm test 通過 16，均 0 失敗 0 跳過。npm run build 通過，Demo 分塊仍有大小提示。bash scripts/verify-phase1.sh 隔離整合通過，含同 JWT 提升管理員後領券、進度、個人券、結帳皆 403 且庫存不變，降回會員後查券、領券、下單成功。git diff --check 通過。
- Reviewer 指出重置提示與 README 舊導覽已不適用，修正後重跑前端測試與建置，複審無阻擋。未目視瀏覽器、未重跑 k6、未更新執行中的一般站。角色變更由下一次請求核對，已開頁面重新整理後切換。

## 2026-12-28 面試 Demo 整合回顧

這次的目標是讓管理員和會員在同一個網站完成展示，並能在下一場面試重新操作。一般站保留資料，壓測環境獨立。以下按遇到的問題整理決策與驗收結果。

| 展示時遇到的問題 | 採用的做法 | 驗證與限制 |
| --- | --- | --- |
| 300 人情境在準備約 210 個帳號時逾時 | [啟動時預熱](#同站管理員壓測與預熱)，同一次啟動內重用帳號，每輪建立新活動 | 一般站查到該批帳號 0 個，隔離站 300 個。這項檢查只驗證資料隔離和帳號準備 |
| 再次展示時，舊活動仍保留領取紀錄 | 需要重領時可建立新活動。要清空展示站才使用[手動重置](#手動重置一般站-demo) | 以待處理事件驗證重置會中止。正常重置保留帳號、商品、操作紀錄和其他 Redis 鍵 |
| 重置後後台顯示「可領餘量 未知」 | [恢復服務後查詢新活動明細](#重置後初始化可領餘量)，沿用首次初始化的庫存保護 | 隔離站重置後直接讀取管理 API 與 Redis，兩邊都是 10 張 |
| 管理員可參與自己發布的活動 | [分離管理員與會員權限](#管理員與會員權限分離)，依資料庫當下角色授權 | 同一張 JWT 升為管理員後，四項會員操作均回 403，庫存不變。改回會員後可查券、領券、結帳 |

### 如何解讀測試紀錄

- [早期壓測實測](#本機即時壓測-demo)涵蓋 40 人搶 10 張與單帳號重送。其後改了預熱流程，並在 Redis 限流後加入角色查詢。舊版延遲數字只能作為當時的紀錄。
- 權限調整後，後端 54 項與前端 16 項測試通過，前端建置及隔離 Compose 整合通過。不同階段重跑的數量不累加。
- 待驗證項目包括新版瀏覽器雙視窗操作，以及角色調整後的 300 人尖峰與 60 秒持續發券。驗收時應分別記錄首送、重送、正式發券、唯一領券人數、庫存與佇列狀態，並列出 P95、P99 和測試環境。

### 文件整理

本次只更新 [README](../README.md) 與本紀錄，目標是讓讀者能選對啟動模式、區分角色與資料範圍，並從操作步驟找到測試證據。純文件變更不適用單元測試。

已核對 README 的 26 個及本紀錄的 32 個相對連結與頁內錨點，並檢查 README 引用的腳本路徑。git diff --check 通過，獨立 Reviewer 未發現阻擋事項。本次未啟動服務或重跑壓測。

# Logging 規範

沿用 SLF4J、MDC 與 ECS JSON。HTTP 回應 X-Request-Id 對應 trace.id，跨佇列用 activity.id 和 event.id 一起查。排程以批次摘要記錄。只允許固定事件名、路由樣板、內部編號、狀態、耗時與錯誤類型等必要欄位。禁止原始 URL、請求內容、憑證、冪等鍵及未清理的例外訊息。

DEBUG 用於高頻結果，INFO 用於重要狀態變更，WARN 用於可復原異常，ERROR 用於最終失敗。交易成功須等提交後記錄。HTTP 狀態與非同步發券結果分開解讀。

## 等級和成本

- RequestTrace 在 Spring Security 前產生 UUID。記錄 HTTP 路由樣板、方法、狀態與 event.duration（奈秒）。未匹配的路由顯示 unmapped。已匹配的身分端點及 403 用 INFO，其他正常請求與多數 4xx 用 DEBUG，5xx 用 ERROR。未處理例外重新拋出，應用日誌只附類型，避免輸出含資料的例外訊息。這時 500 是過濾器的推定值。
- 預扣受理、消費完成各保留 INFO。重送也可能產生紀錄，統計發券請查 PostgreSQL。售罄、限流和重複領券可查 DEBUG 與 coupon.claim.requests。暫時性錯誤的每次重試仍會寫入 WARN，持續故障需留意日誌量。
- TransactionLog 透過 Spring 交易同步記錄 committed、rolled_back 或 unknown。回滾為 DEBUG，未知為 ERROR。沒有交易同步時不產生交易紀錄。結帳會在進入交易時登記券號，建單後登記訂單號。兩者用 trace.id 串接。
- 前端只在瀏覽器記錄 API 狀態及符合 UUID 格式的追蹤碼。4xx 用 debug，網路失敗及 5xx 用 error。Vue 錯誤只記錄執行階段。前端紀錄沒有集中上傳。

## 保存與啟用

本機在 backend 以 local profile 啟動時會額外寫 logs/coupon.log。每檔 10 MB，歷史保留 7 天、封存總量上限 100 MB。Compose 後端用 local driver，每個容器最多 3 個 10 MB 檔案。移除容器後日誌也會移除。Kubernetes 延用標準輸出，由節點管理保存，service.node.name 取自 HOSTNAME，缺省為 local。

短時間排查可設定 LOGGING_LEVEL_LAB_COUPON_OBSERVABILITY=DEBUG 或 LOGGING_LEVEL_LAB_COUPON_CLAIM=DEBUG 後重啟對應服務。結束後移除覆寫。避免全域 DEBUG。第三方框架可能另行輸出例外，分享前仍須檢查。

參閱[錯誤排查手冊](錯誤排查手冊.md)。

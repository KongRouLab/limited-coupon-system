# 限量優惠券系統

[開發計畫](docs/開發計畫.md) · [測試與開發紀錄](docs/log.md)

Phase 1 建立 Vue 首頁、Spring Boot 就緒檢查及 PostgreSQL 遷移。尚未開放領券。

## 本機啟動

需要可拉取映像與套件的 Docker Compose 環境。首次啟動時在根目錄建立本機專用密碼，重啟沿用同一份 .env。

```sh
test -e .env || (umask 077 && echo "DB_PASSWORD=$(openssl rand -hex 24)" > .env)
docker compose up --build -d
docker compose logs backend
curl -fsS http://127.0.0.1:8088/api/ready
```

後端啟動後應回傳 true。開啟 http://127.0.0.1:8088/ 檢查首頁。使用 docker compose down 停止並保留資料卷。

## 測試與建置

- Java 25，在 backend 執行 ./mvnw verify。
- Node 24，在 frontend 執行 npm ci，再執行 npm test 和 npm run build。
- CI 建置兩個映像並執行單測，檢查空庫遷移及重啟後的就緒回應。Flyway 歷史表固定在 public，業務資料表使用 coupon schema。

## Phase 1 整合驗證

測試會自動分配本機連接埠。在根目錄執行 `bash scripts/verify-phase1.sh`。腳本使用獨立的 Compose 專案與暫存資料卷，建置映像、執行單測、檢查首頁、API 與 Flyway V1 成功紀錄，重啟後端再查一次。結束時移除本次測試的容器與資料卷。GitHub Actions 使用同一支腳本。

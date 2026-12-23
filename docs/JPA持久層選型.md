# Phase 2 為什麼改用 JPA 與 Repository？

原本的 AuthService 同時決定登入規則、拼寫 SQL、處理查詢結果。重構後，讀登入流程只要追蹤「查帳號、驗密碼、建立工作階段」。資料表映射放在 Entity，資料存取交給 Spring Data JPA Repository。

## 從登入追到資料表

1. [AuthService.login](../backend/src/main/java/lab/coupon/auth/service/AuthService.java) 把 Email 轉成小寫，再呼叫 accounts.findByEmail。
2. [AccountRepository](../backend/src/main/java/lab/coupon/auth/repository/AccountRepository.java) 以方法名稱描述查詢。Spring Data 依 [Account](../backend/src/main/java/lab/coupon/auth/entity/Account.java) 的 email 欄位查詢 coupon.account。
3. 密碼驗證通過後，Service 建立 [RefreshSession](../backend/src/main/java/lab/coupon/auth/entity/RefreshSession.java)。只保存帳號 UUID，續期核對憑證時無須載入帳號的密碼雜湊。
4. [Flyway V2](../backend/src/main/resources/db/migration/V2__accounts_and_sessions.sql) 保留外鍵和唯一約束。Hibernate 啟動時驗證映射，資料表變更仍透過 migration 完成。

## 兩個並行請求如何避免衝突？

**同時註冊**。先查再寫會讓兩個請求都認為 Email 尚未使用。由資料庫唯一約束決定哪一筆成功，saveAndFlush 讓衝突在註冊流程中回報。測試要求一次 201、一次 409。

**同時續期**。先前以 PostgreSQL UPDATE RETURNING 一次更新並取回帳號。改成 JPA 後，單靠 find 再 save 仍會有競態。[RefreshSessionRepository](../backend/src/main/java/lab/coupon/auth/repository/RefreshSessionRepository.java) 使用以下宣告。

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
Optional<RefreshSession> findByTokenHash(byte[] tokenHash);
```

AuthService.refresh 的交易涵蓋加鎖查詢、過期檢查和輪替。交易內的 Entity 由 Hibernate 追蹤，rotate 修改欄位後，提交時透過 dirty checking 寫回。第二個請求必須等待，第一個提交後舊雜湊已經失效。這個做法增加查詢與鎖等待的成本，未做壓測前不能宣稱效能改善。

**同時登出**。Repository 用 JPQL 依穩定的 familyHash 刪除工作階段，詳見 [登出與續期的競態條件](登出與續期的競態條件.md)。

## 哪裡仍有原生 SQL？

就緒檢查需要 PostgreSQL 的 to_regnamespace 判斷 schema 是否存在，空資料表也要能通過。此查詢封裝在 AccountRepository.schemaReady。應用程式的註冊、登入、續期與登出均使用 JPA。建表腳本及整合測試對 Flyway 歷史表的查核仍使用 SQL。

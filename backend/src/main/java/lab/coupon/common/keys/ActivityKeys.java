package lab.coupon.common.keys;

import java.util.UUID;

// 共用活動 ID 作為 Redis Cluster hash tag，讓預扣 Lua 的所有鍵位於同一個 slot。
public final class ActivityKeys {
    private ActivityKeys() {}

    public static String prefix(UUID id) {
        return "coupon:{" + id + "}:";
    }

    public static String stock(UUID id) {
        return prefix(id) + "stock";
    }

    public static String claims(UUID id) {
        return prefix(id) + "claims";
    }

    public static String events(UUID id) {
        return prefix(id) + "events";
    }
}

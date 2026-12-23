package lab.coupon.activity.redis;

import java.util.UUID;
import lab.coupon.common.keys.ActivityKeys;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class ActivityStockIT {
    @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:8.12").withExposedPorts(6379);

    @Test void initializingAgainPreservesPartialAndSoldOutStock() {
        LettuceConnectionFactory factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        try {
            StringRedisTemplate template = new StringRedisTemplate(factory);
            ActivityStock stock = new ActivityStock(template);
            UUID id = UUID.randomUUID();
            assertThrows(IllegalArgumentException.class, () -> stock.initializeOnce(id, 0));
            assertTrue(ActivityStock.parseRemaining(stock.read(java.util.List.of(id)).getFirst(), 10).isEmpty());
            assertTrue(stock.initializeOnce(id, 10));
            assertEquals(10, ActivityStock.parseRemaining(stock.read(java.util.List.of(id)).getFirst(), 10).orElseThrow());
            template.opsForValue().decrement(ActivityKeys.stock(id), 3);
            assertFalse(stock.initializeOnce(id, 10));
            assertEquals(7, ActivityStock.parseRemaining(stock.read(java.util.List.of(id)).getFirst(), 10).orElseThrow());
            template.opsForValue().decrement(ActivityKeys.stock(id), 7);
            assertFalse(stock.initializeOnce(id, 10));
            assertEquals(0, ActivityStock.parseRemaining(stock.read(java.util.List.of(id)).getFirst(), 10).orElseThrow());
        } finally {
            factory.destroy();
        }
    }
}

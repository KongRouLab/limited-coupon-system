package lab.coupon.claim.redis;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import lab.coupon.activity.dto.ClaimWindow;
import lab.coupon.activity.entity.CouponActivity;
import lab.coupon.activity.redis.ActivityStock;
import lab.coupon.claim.dto.ClaimRequest;
import lab.coupon.claim.dto.ClaimResponse;
import lab.coupon.claim.service.ClaimStatusService;
import lab.coupon.common.exception.BusinessException;
import lab.coupon.common.keys.ActivityKeys;
import lab.coupon.coupon.entity.IssuedCoupon;
import lab.coupon.coupon.repository.IssuedCouponRepository;
import lab.coupon.coupon.service.CouponQueryService;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class ClaimStockIT {
    @Container
    static final GenericContainer<?> redis = new GenericContainer<>("redis:8.12").withExposedPorts(6379);

    private LettuceConnectionFactory factory;
    private StringRedisTemplate template;
    private ClaimStock stock;

    @BeforeEach void connect() {
        factory = new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        stock = new ClaimStock(template);
    }

    @AfterEach void disconnect() { factory.destroy(); }

    private CouponActivity active(int total) {
        Instant now = Instant.now();
        CouponActivity row = new CouponActivity(UUID.randomUUID(), "測試", total,
                now.minusSeconds(60), now.plusSeconds(60), 100);
        row.markReady();
        assertTrue(new ActivityStock(template).initializeOnce(row.id(), total));
        return row;
    }

    private List<String> concurrently(List<Callable<String>> jobs) throws Exception {
        try (java.util.concurrent.ExecutorService pool = Executors.newFixedThreadPool(jobs.size())) {
            List<String> results = new ArrayList<>();
            for (Future<String> future : pool.invokeAll(jobs)) results.add(future.get());
            return results;
        }
    }

    @Test void statusChecksReceiptAndEventButPrefersCommittedCoupon() {
        CouponActivity row = active(1);
        UUID owner = UUID.randomUUID();
        IssuedCouponRepository coupons = org.mockito.Mockito.mock(IssuedCouponRepository.class);
        ClaimStatusService service = new ClaimStatusService(new CouponQueryService(coupons),
                new ClaimReceiptStore(template));
        assertEquals(BusinessException.Reason.NOT_FOUND,
                assertThrows(BusinessException.class,
                        () -> service.status(row.id(), owner)).reason());

        String event = stock.reserve(new ClaimRequest(row.id(), owner, "key"), ClaimWindow.from(row)).substring(7);
        assertEquals(new ClaimResponse("QUEUED", event), service.status(row.id(), owner));
        template.opsForStream().delete(ActivityKeys.events(row.id()), event);
        assertEquals(BusinessException.Reason.UNAVAILABLE,
                assertThrows(BusinessException.class,
                        () -> service.status(row.id(), owner)).reason());

        org.mockito.Mockito.when(coupons.findByActivityIdAndAccountId(row.id(), owner))
                .thenReturn(java.util.Optional.of(new IssuedCoupon(row.id(), owner, event, Instant.now())));
        assertEquals(new ClaimResponse("ISSUED", event), service.status(row.id(), owner));
    }

    @Test void malformedReceiptAndWrongRedisTypeAreUnavailable() {
        UUID activity = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        String key = ActivityKeys.claims(activity);
        ClaimReceiptStore store = new ClaimReceiptStore(template);
        for (String value : List.of("broken", "key:not-an-id")) {
            template.opsForHash().put(key, owner.toString(), value);
            assertEquals(BusinessException.Reason.UNAVAILABLE,
                    assertThrows(BusinessException.class, () -> store.pendingEvent(activity, owner)).reason());
        }
        template.opsForValue().set(key, "wrong-type");
        assertEquals(BusinessException.Reason.UNAVAILABLE,
                assertThrows(BusinessException.class, () -> store.pendingEvent(activity, owner)).reason());
    }

    @Test void concurrentAccountsCannotOversell() throws Exception {
        CouponActivity row = active(3);
        List<Callable<String>> jobs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ClaimRequest request = new ClaimRequest(row.id(), UUID.randomUUID(), "key");
            jobs.add(() -> stock.reserve(request, ClaimWindow.from(row)));
        }
        List<String> results = concurrently(jobs);
        assertEquals(3, results.stream().filter(s -> s.startsWith("QUEUED:")).count());
        assertEquals(17, results.stream().filter("SOLD_OUT"::equals).count());
        assertEquals("0", template.opsForValue().get(ActivityKeys.stock(row.id())));
        assertEquals(3L, template.opsForHash().size(ActivityKeys.claims(row.id())));
        assertEquals(3L, template.opsForStream().size(ActivityKeys.events(row.id())));
    }

    @Test void sameKeyReplaysAndChangingKeyCannotClaimAgain() throws Exception {
        CouponActivity row = active(2);
        ClaimRequest request = new ClaimRequest(row.id(), UUID.randomUUID(), "same");
        List<String> results = concurrently(List.of(() -> stock.reserve(request, ClaimWindow.from(row)),
                () -> stock.reserve(request, ClaimWindow.from(row)), () -> stock.reserve(request, ClaimWindow.from(row))));
        assertTrue(results.getFirst().startsWith("QUEUED:"));
        assertEquals(1, results.stream().distinct().count());
        assertEquals("ALREADY_CLAIMED", stock.reserve(
                new ClaimRequest(row.id(), request.accountId(), "new"),
                ClaimWindow.from(row)
        ));
        assertEquals("1", template.opsForValue().get(ActivityKeys.stock(row.id())));
        assertEquals(1L, template.opsForStream().size(ActivityKeys.events(row.id())));
    }

    @Test void damagedKeysDoNotDeductStock() {
        CouponActivity row = active(2);
        ClaimRequest request = new ClaimRequest(row.id(), UUID.randomUUID(), "key");
        template.opsForValue().set(ActivityKeys.events(row.id()), "wrong-type");
        assertEquals("INVALID_STOCK", stock.reserve(request, ClaimWindow.from(row)));
        assertEquals("2", template.opsForValue().get(ActivityKeys.stock(row.id())));
        template.delete(ActivityKeys.stock(row.id()));
        assertEquals("INVALID_STOCK", stock.reserve(request, ClaimWindow.from(row)));
    }

    @Test void deletedEventBlocksReplayAndNewClaims() {
        CouponActivity row = active(2);
        ClaimRequest request = new ClaimRequest(row.id(), UUID.randomUUID(), "first");
        String queued = stock.reserve(request, ClaimWindow.from(row));
        assertTrue(queued.startsWith("QUEUED:"));
        template.opsForStream().delete(ActivityKeys.events(row.id()), queued.substring(7));
        assertEquals("INVALID_STOCK", stock.reserve(request, ClaimWindow.from(row)));
        assertEquals("INVALID_STOCK", stock.reserve(
                new ClaimRequest(row.id(), UUID.randomUUID(), "next"),
                ClaimWindow.from(row)
        ));
        assertEquals("1", template.opsForValue().get(ActivityKeys.stock(row.id())));
    }

    @Test void rateLimitIsScopedByAccountAndActivity() {
        CouponActivity row = active(2);
        ClaimRequest request = new ClaimRequest(row.id(), UUID.randomUUID(), "key");
        for (int i = 0; i < 5; i++) assertEquals(0, stock.retryAfterMillis(request, 5, 10000));
        assertTrue(stock.retryAfterMillis(request, 5, 10000) > 0);
        assertEquals(0, stock.retryAfterMillis(new ClaimRequest(row.id(), UUID.randomUUID(), "key"), 5, 10000));
        assertEquals(0, stock.retryAfterMillis(new ClaimRequest(UUID.randomUUID(), request.accountId(), "key"), 5, 10000));
    }

    @Test void redisChecksActivityWindowAndPausedState() {
        Instant now = Instant.now();
        CouponActivity future = new CouponActivity(UUID.randomUUID(), "未開始", 3,
                now.plusSeconds(60), now.plusSeconds(120), 100);
        CouponActivity past = new CouponActivity(UUID.randomUUID(), "已結束", 3,
                now.minusSeconds(120), now.minusSeconds(60), 100);
        CouponActivity paused = active(3);
        paused.pause();
        assertEquals("UPCOMING", stock.reserve(
                new ClaimRequest(future.id(), UUID.randomUUID(), "key"),
                ClaimWindow.from(future)
        ));
        assertEquals("ENDED", stock.reserve(
                new ClaimRequest(past.id(), UUID.randomUUID(), "key"),
                ClaimWindow.from(past)
        ));
        assertEquals("UNAVAILABLE", stock.reserve(
                new ClaimRequest(paused.id(), UUID.randomUUID(), "key"),
                ClaimWindow.from(paused)
        ));
    }
}

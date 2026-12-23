package lab.coupon.activity.redis;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ActivityStockTest {
    @Test void soldOutIsDifferentFromMissing() {
        assertEquals(OptionalInt.of(0), ActivityStock.parseRemaining("0", 10));
        assertEquals(OptionalInt.of(10), ActivityStock.parseRemaining("10", 10));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-1", "11", "x", "01", "2147483648"})
    void invalidStockIsNotAUsableCount(String raw) {
        assertTrue(ActivityStock.parseRemaining(raw, 10).isEmpty());
    }
}

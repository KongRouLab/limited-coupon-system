package lab.coupon;

import com.zaxxer.hikari.HikariConfig;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.util.PropertyPlaceholderHelper;
import java.io.IOException;
import java.util.Properties;
import static org.junit.jupiter.api.Assertions.*;

class PoolConfigTest {
    private int poolSize(Properties overrides) throws IOException {
        var config = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        var raw = config.getProperty("spring.datasource.hikari.maximum-pool-size");
        var value = new PropertyPlaceholderHelper("${", "}", ":", null, false)
                .replacePlaceholders(raw, overrides);
        var pool = new HikariConfig();
        pool.setMaximumPoolSize(Integer.parseInt(value));
        return pool.getMaximumPoolSize();
    }

    @Test void defaultLimit() throws IOException {
        assertEquals(10, poolSize(new Properties()));
    }

    @Test void overrideLimit() throws IOException {
        var env = new Properties();
        env.setProperty("DB_POOL_SIZE", "4");
        assertEquals(4, poolSize(env));
    }

    @Test void rejectZero() {
        var env = new Properties();
        env.setProperty("DB_POOL_SIZE", "0");
        assertThrows(IllegalArgumentException.class, () -> poolSize(env));
    }
}

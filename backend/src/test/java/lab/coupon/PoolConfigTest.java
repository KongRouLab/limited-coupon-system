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
        Properties config = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        String raw = config.getProperty("spring.datasource.hikari.maximum-pool-size");
        String value = new PropertyPlaceholderHelper("${", "}", ":", null, false)
                .replacePlaceholders(raw, overrides);
        HikariConfig pool = new HikariConfig();
        pool.setMaximumPoolSize(Integer.parseInt(value));
        return pool.getMaximumPoolSize();
    }

    @Test void defaultLimit() throws IOException {
        assertEquals(10, poolSize(new Properties()));
    }

    @Test void overrideLimit() throws IOException {
        Properties env = new Properties();
        env.setProperty("DB_POOL_SIZE", "4");
        assertEquals(4, poolSize(env));
    }

    @Test void rejectZero() {
        Properties env = new Properties();
        env.setProperty("DB_POOL_SIZE", "0");
        assertThrows(IllegalArgumentException.class, () -> poolSize(env));
    }
}

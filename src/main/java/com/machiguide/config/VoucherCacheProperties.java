package com.machiguide.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Data
@Component
@ConfigurationProperties(prefix = "machi-guide.cache.voucher-list")
public class VoucherCacheProperties {
    /**
     * Cache mode:
     * mysql = database only
     * redis = Redis with database fallback
     * caffeine = local cache with Redis and database fallback
     */
    private String mode = "caffeine";

    /**
     * Refresh the local cache after this duration.
     */
    private Duration refreshAfterWrite = Duration.ofSeconds(5);

    /**
     * Expire the local cache after this duration.
     */
    private Duration expireAfterWrite = Duration.ofMinutes(10);

    /**
     * Redis cache expiration duration.
     */
    private Duration redisTtl = Duration.ofMinutes(10);
}

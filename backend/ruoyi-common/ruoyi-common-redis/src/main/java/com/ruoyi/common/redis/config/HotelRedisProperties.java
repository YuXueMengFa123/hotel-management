package com.ruoyi.common.redis.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 酒店公共 Redis 键与 TTL 约定。
 */
@ConfigurationProperties(prefix = "hotel.redis")
public class HotelRedisProperties
{
    private String keyPrefix = "hotel";
    private Duration defaultTtl = Duration.ofHours(1);
    private Duration mqIdempotencyTtl = Duration.ofHours(24);

    public String getKeyPrefix()
    {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix)
    {
        this.keyPrefix = keyPrefix;
    }

    public Duration getDefaultTtl()
    {
        return defaultTtl;
    }

    public void setDefaultTtl(Duration defaultTtl)
    {
        this.defaultTtl = defaultTtl;
    }

    public Duration getMqIdempotencyTtl()
    {
        return mqIdempotencyTtl;
    }

    public void setMqIdempotencyTtl(Duration mqIdempotencyTtl)
    {
        this.mqIdempotencyTtl = mqIdempotencyTtl;
    }
}

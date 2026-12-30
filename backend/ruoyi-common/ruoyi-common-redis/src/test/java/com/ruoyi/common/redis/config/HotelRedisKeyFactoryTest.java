package com.ruoyi.common.redis.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class HotelRedisKeyFactoryTest
{
    private HotelRedisKeyFactory factory()
    {
        HotelRedisProperties properties = new HotelRedisProperties();
        properties.setKeyPrefix("hotel-test");
        properties.setDefaultTtl(Duration.ofMinutes(30));
        return new HotelRedisKeyFactory(properties);
    }

    @Test
    void isolatesTenantAndGlobalKeys()
    {
        HotelRedisKeyFactory factory = factory();
        assertEquals("hotel-test:tenant:1001:scope:user", factory.tenantKey(1001, "scope", "user"));
        assertNotEquals(factory.tenantKey(1001, "scope", "user"), factory.tenantKey(1002, "scope", "user"));
        assertEquals("hotel-test:global:lock:key1", factory.globalKey("lock", "key1"));
        assertEquals(1800, factory.defaultTtlSeconds());
    }

    @Test
    void rejectsInvalidTenantAndUnsafeSegments()
    {
        HotelRedisKeyFactory factory = factory();
        assertThrows(IllegalArgumentException.class, () -> factory.tenantKey(0, "scope", "user"));
        assertThrows(IllegalArgumentException.class, () -> factory.tenantKey(-1, "scope", "user"));
        assertThrows(IllegalArgumentException.class, () -> factory.globalKey("bad space", "id"));
        assertThrows(IllegalArgumentException.class, () -> factory.tenantKey(1, "x", "a:b*c"));
    }

    @Test
    void hashesRawIdDeterministically()
    {
        HotelRedisKeyFactory factory = factory();
        String first = factory.hashedGlobalKey("mq", "group|event:1");
        assertEquals(first, factory.hashedGlobalKey("mq", "group|event:1"));
        assertTrue(first.startsWith("hotel-test:global:mq:"));
    }
}

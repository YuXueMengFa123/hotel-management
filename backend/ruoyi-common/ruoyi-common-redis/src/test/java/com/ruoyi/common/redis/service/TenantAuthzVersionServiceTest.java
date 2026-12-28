package com.ruoyi.common.redis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class TenantAuthzVersionServiceTest
{
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);

    private final TenantAuthzVersionService service = new TenantAuthzVersionService(redisTemplate);

    @Test
    void incrementsOnlyExistingTenantKey()
    {
        when(redisTemplate.execute(any(RedisScript.class), eq(java.util.List.of("hotel:tenant:1001:authz-version"))))
                .thenReturn(2L);

        assertEquals(2L, service.incrementTenantVersion(1001L));
    }

    @Test
    void refusesToCreateMissingTenantKey()
    {
        when(redisTemplate.execute(any(RedisScript.class), eq(java.util.List.of("hotel:tenant:1001:authz-version"))))
                .thenReturn(-1L);

        assertThrows(IllegalStateException.class, () -> service.incrementTenantVersion(1001L));
    }

    @Test
    void refusesToCreateMissingMembershipKey()
    {
        when(redisTemplate.execute(any(RedisScript.class),
                eq(java.util.List.of("hotel:tenant:1001:membership:2001:authz-version")))).thenReturn(-1L);

        assertThrows(IllegalStateException.class, () -> service.incrementMembershipVersion(1001L, 2001L));
    }
}

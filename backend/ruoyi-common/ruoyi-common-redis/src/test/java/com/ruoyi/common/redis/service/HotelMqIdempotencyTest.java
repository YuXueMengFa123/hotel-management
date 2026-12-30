package com.ruoyi.common.redis.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import com.ruoyi.common.redis.config.HotelRedisKeyFactory;
import com.ruoyi.common.redis.config.HotelRedisProperties;

class HotelMqIdempotencyTest
{
    private StringRedisTemplate redis;
    private ValueOperations<String, String> values;
    private HotelMqIdempotency idempotency;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp()
    {
        redis = mock(StringRedisTemplate.class);
        values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        HotelRedisProperties properties = new HotelRedisProperties();
        properties.setMqIdempotencyTtl(Duration.ofHours(1));
        idempotency = new HotelMqIdempotency(redis, new HotelRedisKeyFactory(properties), properties);
    }

    @AfterEach
    void tearDown()
    {
        idempotency.destroy();
    }

    @Test
    void executesOnceAndSkipsDuplicate()
    {
        when(redis.hasKey(anyString())).thenReturn(false);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        AtomicBoolean ran = new AtomicBoolean();
        assertTrue(idempotency.executeOnce("group", "event-1", () -> ran.set(true)));
        assertTrue(ran.get());
        verify(values).set(anyString(), anyString(), any(Duration.class));
        when(redis.hasKey(anyString())).thenReturn(true);
        assertFalse(idempotency.executeOnce("group", "event-1", () -> ran.set(false)));
        assertTrue(ran.get());
    }

    @Test
    void locksWithUniqueTokenRatherThanAConstant()
    {
        when(redis.hasKey(anyString())).thenReturn(false);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        when(values.setIfAbsent(anyString(), captor.capture(), any(Duration.class))).thenReturn(true);

        idempotency.executeOnce("group", "event-token", () -> { });

        assertFalse(captor.getValue().isBlank());
        assertNotEquals("1", captor.getValue());
    }

    @Test
    void releasesLockAndRethrowsWhenBusinessFails()
    {
        when(redis.hasKey(anyString())).thenReturn(false);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        assertThrows(IllegalStateException.class,
                () -> idempotency.executeOnce("group", "event-2", () -> {
                    throw new IllegalStateException("handler failed");
                }));
        verify(redis, never()).delete(anyString());
    }

    @Test
    void throwsWhenAnotherConsumerHoldsTheMessage()
    {
        when(redis.hasKey(anyString())).thenReturn(false);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        assertThrows(IllegalStateException.class,
                () -> idempotency.executeOnce("group", "event-3", () -> { }));
    }

    @Test
    void rechecksDoneMarkerAfterLockAcquisition()
    {
        when(redis.hasKey(anyString())).thenReturn(false, true);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        AtomicBoolean ran = new AtomicBoolean();
        assertFalse(idempotency.executeOnce("group", "event-4", () -> ran.set(true)));
        assertFalse(ran.get());
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void rejectsBlankIdempotencyParameters()
    {
        assertThrows(IllegalArgumentException.class,
                () -> idempotency.executeOnce(" ", "event-5", () -> { }));
        assertThrows(IllegalArgumentException.class,
                () -> idempotency.executeOnce("group", "", () -> { }));
    }

}

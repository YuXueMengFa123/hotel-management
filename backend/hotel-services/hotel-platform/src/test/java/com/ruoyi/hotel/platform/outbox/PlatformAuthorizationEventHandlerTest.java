package com.ruoyi.hotel.platform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.MDC;
import com.ruoyi.common.core.event.HotelEvent;
import com.ruoyi.common.core.event.HotelEventSigner;
import com.ruoyi.common.core.event.HotelEventVerificationException;
import com.ruoyi.common.core.event.HotelEventVerifier;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.common.redis.service.HotelMqIdempotency;

class PlatformAuthorizationEventHandlerTest
{
    @Test
    void verifiesEventAndRestoresExplicitServiceContext() throws Exception
    {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelEventSigner signer = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate());
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(
                List.of(new HotelContextKey("platform-t3", "hotel-platform", pair.getPublic())));
        HotelEventVerifier verifier = new HotelEventVerifier(registry, List.of("hotel-platform"),
                Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED")));
        HotelEvent event = new HotelEvent("event-1", "TENANT_STATUS_CHANGED", 1, Instant.now().toString(),
                "trace-1", 1001L, "hotel-platform", "TENANT", "1001", Map.of("tenantId", 1001L), false);
        String signed = signer.sign(event);
        MDC.put("traceId", "outer-trace");
        AtomicReference<TenantContext> captured = new AtomicReference<>();
        HotelMqIdempotency idempotency = mock(HotelMqIdempotency.class);
        when(idempotency.executeOnce(eq("hotel-platform-consumer"), eq("event-1"), any(Runnable.class)))
                .thenAnswer(invocation ->
                {
                    ((Runnable) invocation.getArgument(2)).run();
                    return true;
                });

        new PlatformAuthorizationEventHandler(verifier, provider(idempotency), "hotel-platform-consumer")
                .handle(signed, verified ->
                captured.set(TenantContextHolder.get()));

        assertNotNull(captured.get());
        assertEquals(PrincipalType.SERVICE, captured.get().principalType());
        assertEquals(1001L, captured.get().tenantId());
        assertEquals("trace-1", captured.get().traceId());
        assertEquals("hotel-platform", captured.get().origin());
        assertTrue(captured.get().expiresAt() > Instant.now().getEpochSecond());
        assertNull(TenantContextHolder.get());
        assertEquals("outer-trace", MDC.get("traceId"));
    }

    @Test
    void rejectsTamperedEventBeforeRunningAction() throws Exception
    {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelEventSigner signer = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate());
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(
                List.of(new HotelContextKey("platform-t3", "hotel-platform", pair.getPublic())));
        HotelEventVerifier verifier = new HotelEventVerifier(registry, List.of("hotel-platform"),
                Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED")));
        HotelEvent event = new HotelEvent("event-2", "TENANT_STATUS_CHANGED", 1, Instant.now().toString(),
                "trace-2", 1001L, "hotel-platform", "TENANT", "1001", Map.of("tenantId", 1001L), false);
        String signed = signer.sign(event);

        assertThrows(HotelEventVerificationException.class,
                () -> new PlatformAuthorizationEventHandler(verifier, provider(null), "hotel-platform-consumer")
                        .handle(signed + "x", e ->
                {
                    throw new AssertionError("Action must not run for an invalid event");
                }));
        assertNull(TenantContextHolder.get());
    }

    @Test
    void refusesToRunActionWhenIdempotencyComponentIsUnavailable() throws Exception
    {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelEventSigner signer = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate());
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(
                List.of(new HotelContextKey("platform-t3", "hotel-platform", pair.getPublic())));
        HotelEventVerifier verifier = new HotelEventVerifier(registry, List.of("hotel-platform"),
                Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED")));
        HotelEvent event = new HotelEvent("event-3", "TENANT_STATUS_CHANGED", 1, Instant.now().toString(),
                "trace-3", 1001L, "hotel-platform", "TENANT", "1001", Map.of("tenantId", 1001L), false);
        String signed = signer.sign(event);
        AtomicBoolean ran = new AtomicBoolean();

        assertThrows(IllegalStateException.class,
                () -> new PlatformAuthorizationEventHandler(verifier, provider(null), "hotel-platform-consumer")
                        .handle(signed, e -> ran.set(true)));
        assertFalse(ran.get());
        assertNull(TenantContextHolder.get());
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<HotelMqIdempotency> provider(HotelMqIdempotency idempotency)
    {
        ObjectProvider<HotelMqIdempotency> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(idempotency);
        return provider;
    }
}

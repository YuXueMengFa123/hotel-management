package com.ruoyi.hotel.platform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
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

        new PlatformAuthorizationEventHandler(verifier).handle(signed, verified ->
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
                () -> new PlatformAuthorizationEventHandler(verifier).handle(signed + "x", e ->
                {
                    throw new AssertionError("Action must not run for an invalid event");
                }));
        assertNull(TenantContextHolder.get());
    }
}

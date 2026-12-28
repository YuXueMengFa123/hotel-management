package com.ruoyi.common.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;

class HotelEventTokenTest
{
    private static KeyPair keyPair() throws Exception
    {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static HotelEvent event(Long tenantId, String sourceService, String eventType)
    {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        return new HotelEvent("event-1", eventType, 1, Instant.now().toString(), "trace-1", tenantId,
                sourceService, "TENANT", "1001", payload, tenantId == null);
    }

    private static HotelEventVerifier verifier(KeyPair keyPair, List<String> sources,
            Map<String, List<String>> types)
    {
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(
                List.of(new HotelContextKey("platform-t3", "hotel-platform", keyPair.getPublic())));
        return new HotelEventVerifier(registry, sources, types);
    }

    @Test
    void signsAndVerifiesTenantEvent() throws Exception
    {
        KeyPair pair = keyPair();
        String token = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate())
                .sign(event(1001L, "hotel-platform", "TENANT_STATUS_CHANGED"));
        HotelEvent verified = verifier(pair, List.of("hotel-platform"),
                Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED"))).verify(token);

        assertEquals("event-1", verified.eventId());
        assertEquals(1001L, verified.tenantId());
        assertEquals("trace-1", verified.traceId());
        assertEquals("hotel-platform", verified.sourceService());
        assertEquals("1001", verified.aggregateId());
    }

    @Test
    void rejectsTamperedSignature() throws Exception
    {
        KeyPair pair = keyPair();
        String token = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate())
                .sign(event(1001L, "hotel-platform", "TENANT_STATUS_CHANGED"));
        // 修改签名段中间的字符，避免只改到 Base64URL 末尾未使用位导致解码后签名不变。
        int signatureStart = token.lastIndexOf('.') + 1;
        char original = token.charAt(signatureStart + 10);
        String tampered = token.substring(0, signatureStart + 10)
                + (original == 'A' ? 'B' : 'A')
                + token.substring(signatureStart + 11);

        assertThrows(HotelEventVerificationException.class,
                () -> verifier(pair, List.of("hotel-platform"),
                        Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED"))).verify(tampered));
    }

    @Test
    void rejectsUnlistedEventTypeAndSource() throws Exception
    {
        KeyPair pair = keyPair();
        String token = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate())
                .sign(event(1001L, "hotel-platform", "TENANT_STATUS_CHANGED"));

        assertThrows(HotelEventVerificationException.class,
                () -> verifier(pair, List.of("hotel-platform"), Map.of("hotel-platform", List.of("OTHER")))
                        .verify(token));
        assertThrows(HotelEventVerificationException.class,
                () -> verifier(pair, List.of("other-service"),
                        Map.of("hotel-platform", List.of("TENANT_STATUS_CHANGED"))).verify(token));
    }

    @Test
    void allowsExplicitPlatformLevelEvent() throws Exception
    {
        KeyPair pair = keyPair();
        String token = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate())
                .sign(event(null, "hotel-platform", "PLATFORM_CHANGED"));
        HotelEvent verified = verifier(pair, List.of("hotel-platform"),
                Map.of("hotel-platform", List.of("PLATFORM_CHANGED"))).verify(token);

        assertTrue(verified.platformEvent());
        assertEquals(null, verified.tenantId());
    }

    @Test
    void signerRejectsMismatchedSourceService() throws Exception
    {
        KeyPair pair = keyPair();
        HotelEventSigner signer = new HotelEventSigner("hotel-platform", "platform-t3", pair.getPrivate());
        assertThrows(IllegalArgumentException.class,
                () -> signer.sign(event(1001L, "other-service", "TENANT_STATUS_CHANGED")));
    }
}

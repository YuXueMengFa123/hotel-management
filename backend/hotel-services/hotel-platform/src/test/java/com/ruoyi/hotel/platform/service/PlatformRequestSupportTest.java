package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;

@ExtendWith(MockitoExtension.class)
class PlatformRequestSupportTest
{
    @Mock
    private PlatformAuditService auditService;

    private HotelContextSigner signer;
    private HotelContextVerifier verifier;
    private PlatformRequestSupport support;
    private String platformToken;
    private String userToken;
    private String serviceToken;

    @BeforeEach
    void setUp() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        verifier = new HotelContextVerifier(new HotelContextKeyRegistry(List.of(
                new HotelContextKey("gw-1", "ruoyi-gateway", keyPair.getPublic()))));
        support = new PlatformRequestSupport(verifier, auditService);
        platformToken = signer.sign(base().principalType(PrincipalType.PLATFORM).userId(9001L)
                .permissions(Set.of("platform:config:read")).traceId("trace-platform").build());
        userToken = signer.sign(base().principalType(PrincipalType.USER).tenantId(100L).membershipId(200L)
                .userId(300L).permissions(Set.of("platform:config:read")).traceId("trace-user").build());
        serviceToken = signer.sign(base().principalType(PrincipalType.SERVICE).traceId("trace-service").build());
    }

    private HotelContextClaims.Builder base()
    {
        long now = Instant.now().getEpochSecond();
        return HotelContextClaims.builder().version(1).issuer("ruoyi-gateway").audience("hotel-platform")
                .origin("gateway").issuedAt(now - 10).expiresAt(now + 600);
    }

    @Test
    void platformWithPermissionReturnsWrappedData()
    {
        R<String> result = support.call(platformToken, "GET", "/platform/configs", "platform:config:read", null, null,
                claims -> "ok");

        assertEquals(200, result.getCode());
        assertEquals("ok", result.getData());
        verify(auditService, never()).record(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void platformMissingPermissionReturns403AndWritesDeniedAudit()
    {
        AtomicBoolean called = new AtomicBoolean(false);
        R<String> result = support.call(platformToken, "PUT", "/platform/configs/hotel.name",
                "platform:config:update", null, null, claims -> {
                    called.set(true);
                    return "not-called";
                });

        assertEquals(403, result.getCode());
        assertEquals("PERMISSION_DENIED", error(result).get("errorCode"));
        assertFalse(called.get());
        verify(auditService).recordAccessDenied(eq(0L), eq(9001L), eq("trace-platform"), eq("PUT"),
                eq("/platform/configs/hotel.name"), eq("platform:config:update"), eq("PERMISSION_DENIED"),
                anyString());
    }

    @Test
    void nonPlatformPrincipalReturns403WithItsTenantInAudit()
    {
        R<String> result = support.call(userToken, "GET", "/platform/cities", "platform:city:read", null, null,
                claims -> "no");

        assertEquals(403, result.getCode());
        assertEquals("PERMISSION_DENIED", error(result).get("errorCode"));
        verify(auditService).recordAccessDenied(eq(100L), eq(300L), eq("trace-user"), eq("GET"),
                eq("/platform/cities"), eq("platform:city:read"), eq("PERMISSION_DENIED"), anyString());
    }

    @Test
    void invalidTokenIsUnauthenticatedWithoutBusinessAudit()
    {
        R<String> result = support.call("invalid.token.value", "GET", "/platform/configs", "platform:config:read",
                null, null, claims -> "no");

        assertEquals(401, result.getCode());
        assertEquals("UNAUTHENTICATED", error(result).get("errorCode"));
        verify(auditService, never()).recordAccessDenied(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), anyString(), anyString(),
                anyString(), anyString(), anyString());
    }

    @Test
    void businessConflictMapsErrorAndWritesRejectedAuditThatCannotMaskResponse()
    {
        doThrow(new ServiceException("审计服务不可用", 503)).when(auditService).recordRejected(
                eq(0L), eq(9001L), eq("trace-platform"), eq("CITY_UPDATED"), eq("UPDATE"), eq("PUT"),
                eq("/platform/cities/5"), eq("5"), eq("VERSION_CONFLICT"));

        R<String> result = support.call(platformToken, "PUT", "/platform/cities/5", "platform:config:read",
                "CITY_UPDATED", "UPDATE", claims -> {
                    throw new PlatformApiException(409, "VERSION_CONFLICT", "城市版本已变化",
                            Map.of("currentVersion", 4L));
                });

        assertEquals(409, result.getCode());
        Map<String, Object> error = error(result);
        assertEquals("VERSION_CONFLICT", error.get("errorCode"));
        assertEquals(Map.of("currentVersion", 4L), error.get("details"));
        verify(auditService).recordRejected(0L, 9001L, "trace-platform", "CITY_UPDATED", "UPDATE", "PUT",
                "/platform/cities/5", "5", "VERSION_CONFLICT");
    }

    @Test
    void serviceExceptionDoesNotLeakInternalMessage()
    {
        R<String> result = support.call(platformToken, "GET", "/platform/configs", "platform:config:read", null, null,
                claims -> {
                    throw new ServiceException("审计写入客户端未配置", 503);
                });

        assertEquals(503, result.getCode());
        assertEquals("DEPENDENCY_UNAVAILABLE", error(result).get("errorCode"));
        assertEquals("服务暂不可用，请稍后重试", result.getMsg());
        assertNotNull(result.getData());
    }

    @Test
    void internalEndpointAllowsOnlyServiceContext()
    {
        R<String> allowed = support.callService(serviceToken, "GET", "/internal/cities/SH", () -> "city");
        R<String> denied = support.callService(platformToken, "GET", "/internal/cities/SH", () -> "city");

        assertEquals(200, allowed.getCode());
        assertEquals("city", allowed.getData());
        assertEquals(403, denied.getCode());
        assertEquals("PERMISSION_DENIED", error(denied).get("errorCode"));
        verify(auditService).recordAccessDenied(eq(0L), eq(9001L), eq("trace-platform"), eq("GET"),
                eq("/internal/cities/SH"), eq("SERVICE"), eq("PERMISSION_DENIED"), anyString());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> error(R<?> result)
    {
        return (Map<String, Object>) result.getData();
    }
}

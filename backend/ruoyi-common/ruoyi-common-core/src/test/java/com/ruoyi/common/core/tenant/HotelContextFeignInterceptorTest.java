package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import com.ruoyi.common.core.constant.SecurityConstants;
import feign.RequestTemplate;
import feign.Target;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HotelContextFeignInterceptorTest
{
    private static final long NOW = Instant.now().getEpochSecond();

    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    private static TenantContext userContext(String origin, long expiresAt)
    {
        return new TenantContext(PrincipalType.USER, 1001L, 2001L, 3001L,
                "trace-1", new TenantScope("ALL_MERCHANT", Set.of(), Set.of()), "ADMIN_WEB", origin, expiresAt);
    }

    private static HotelContextVerifier verifier(KeyPair keyPair, String issuer)
    {
        return new HotelContextVerifier(new HotelContextKeyRegistry(List.of(
                new HotelContextKey("order-1", issuer, keyPair.getPublic()))));
    }

    private static RequestTemplate template(String targetName)
    {
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(new Target.HardCodedTarget<>(Object.class, targetName, "http://" + targetName));
        return template;
    }

    @Test
    void replacesContextWithResignedTokenForFeignTarget() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("hotel-order", "order-1", keyPair.getPrivate());
        TenantContextHolder.set(userContext("ruoyi-gateway", NOW + 120));
        RequestTemplate template = template("hotel-platform");
        template.header(SecurityConstants.HOTEL_CONTEXT, "stale-token");

        new HotelContextFeignInterceptor(() -> signer).apply(template);

        String token = header(template, SecurityConstants.HOTEL_CONTEXT);
        assertTrue(token != null && !token.equals("stale-token"));
        HotelContextClaims claims = verifier(keyPair, "hotel-order").verify(token, "hotel-platform");
        assertEquals("hotel-order", claims.issuer());
        assertEquals("ruoyi-gateway", claims.origin());
        assertEquals(PrincipalType.USER, claims.principalType());
        assertEquals(1001L, claims.tenantId());
        assertEquals(2001L, claims.membershipId());
        assertEquals(3001L, claims.userId());
        assertEquals(NOW + 120, claims.expiresAt());
    }

    @Test
    void removesStaleContextWhenNoTrustedContextExists()
    {
        RequestTemplate template = template("hotel-platform");
        template.header(SecurityConstants.HOTEL_CONTEXT, "stale-token");

        new HotelContextFeignInterceptor(() -> null).apply(template);

        assertNull(header(template, SecurityConstants.HOTEL_CONTEXT));
    }

    @Test
    void failsClosedWhenTrustedContextExistsWithoutSigner()
    {
        TenantContextHolder.set(userContext("ruoyi-gateway", NOW + 120));
        RequestTemplate template = template("hotel-platform");

        assertThrows(IllegalStateException.class,
                () -> new HotelContextFeignInterceptor(() -> null).apply(template));
        assertNull(header(template, SecurityConstants.HOTEL_CONTEXT));
    }

    @Test
    void failsClosedWhenTrustedContextIsExpired() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("hotel-order", "order-1", keyPair.getPrivate());
        TenantContextHolder.set(userContext("ruoyi-gateway", NOW - 1));
        RequestTemplate template = template("hotel-platform");
        template.header(SecurityConstants.HOTEL_CONTEXT, "stale-token");

        assertThrows(IllegalStateException.class,
                () -> new HotelContextFeignInterceptor(() -> signer).apply(template));
        assertNull(header(template, SecurityConstants.HOTEL_CONTEXT));
    }

    private static String header(RequestTemplate template, String name)
    {
        return template.headers().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                .flatMap(entry -> entry.getValue().stream())
                .findFirst().orElse(null);
    }
}

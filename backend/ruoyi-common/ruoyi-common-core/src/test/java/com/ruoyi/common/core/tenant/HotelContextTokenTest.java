package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

class HotelContextTokenTest
{
    private static final long NOW = Instant.now().getEpochSecond();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static KeyPair newKeyPair() throws Exception
    {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static HotelContextClaims.Builder userClaims()
    {
        return HotelContextClaims.builder()
                .version(1)
                .issuer("ruoyi-gateway")
                .audience("hotel-order")
                .origin("ruoyi-gateway")
                .principalType(PrincipalType.USER)
                .tenantId(1001L)
                .membershipId(2001L)
                .userId(3001L)
                .traceId("trace-1")
                .scope(new TenantScope("ALL_MERCHANT", Set.of(), Set.of()))
                .clientSource("ADMIN_WEB")
                .issuedAt(NOW)
                .expiresAt(NOW + 120);
    }

    private static HotelContextVerifier verifier(KeyPair keyPair, String keyIssuer)
    {
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(List.of(
                new HotelContextKey("gw-1", keyIssuer, keyPair.getPublic())));
        return new HotelContextVerifier(registry);
    }

    @Test
    void parsesPemKeysAndEnforcesAllowedIssuers() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        String token = signer.sign(userClaims().build());
        String publicPem = "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                        .encodeToString(keyPair.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(List.of(
                new HotelContextKey("gw-1", "ruoyi-gateway", HotelContextKeyFactory.publicKey(publicPem))));

        HotelContextClaims verified = new HotelContextVerifier(registry, List.of("ruoyi-gateway"))
                .verify(token, "hotel-order");
        assertEquals(PrincipalType.USER, verified.principalType());

        HotelContextVerifier restricted = new HotelContextVerifier(registry, List.of("another-issuer"));
        assertThrows(HotelContextVerificationException.class, () -> restricted.verify(token, "hotel-order"));
    }

    @Test
    void signsAndVerifiesUserContext() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        String token = signer.sign(userClaims().build());

        String[] parts = token.split("\\.");
        JsonNode header = MAPPER.readTree(Base64.getUrlDecoder().decode(parts[0]));
        assertEquals("EdDSA", header.get("alg").asText());
        assertEquals("hotel-context+jwt", header.get("typ").asText());
        assertEquals("gw-1", header.get("kid").asText());

        HotelContextClaims verified = verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-order");
        assertEquals(1, verified.version());
        assertEquals("ruoyi-gateway", verified.issuer());
        assertEquals("hotel-order", verified.audience());
        assertEquals("ruoyi-gateway", verified.origin());
        assertEquals(PrincipalType.USER, verified.principalType());
        assertEquals(1001L, verified.tenantId());
        assertEquals(2001L, verified.membershipId());
        assertEquals(3001L, verified.userId());
        assertEquals("trace-1", verified.traceId());
        assertEquals("ALL_MERCHANT", verified.scope().type());
        assertEquals("ADMIN_WEB", verified.clientSource());
        assertEquals(NOW, verified.issuedAt());
        assertEquals(NOW + 120, verified.expiresAt());

        TenantContext tenantContext = verified.toTenantContext();
        assertEquals(PrincipalType.USER, tenantContext.principalType());
        assertEquals(1001L, tenantContext.tenantId());
        assertEquals(2001L, tenantContext.membershipId());
        assertEquals(3001L, tenantContext.userId());
        assertEquals("trace-1", tenantContext.traceId());
        assertEquals("ruoyi-gateway", tenantContext.origin());
        assertEquals(NOW + 120, tenantContext.expiresAt());
    }

    @Test
    void rejectsTamperedPayload() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().build());
        String[] parts = token.split("\\.");
        ObjectNode payload = (ObjectNode) MAPPER.readTree(Base64.getUrlDecoder().decode(parts[1]));
        payload.put("tenantId", 9999L);
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MAPPER.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8));
        String tampered = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(keyPair, "ruoyi-gateway").verify(tampered, "hotel-order"));
    }

    @Test
    void rejectsExpiredContext() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().issuedAt(NOW - 300).expiresAt(NOW - 60).build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-order"));
    }

    @Test
    void rejectsWrongAudience() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-other"));
    }

    @Test
    void rejectsIssuerThatDoesNotMatchRegisteredKey() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(keyPair, "another-issuer").verify(token, "hotel-order"));
    }

    @Test
    void rejectsUnknownKeyId() throws Exception
    {
        KeyPair trusted = newKeyPair();
        KeyPair untrusted = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-2", untrusted.getPrivate())
                .sign(userClaims().build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(trusted, "ruoyi-gateway").verify(token, "hotel-order"));
    }

    @Test
    void rejectsSignatureFromUntrustedKeyWithSameKeyId() throws Exception
    {
        KeyPair trusted = newKeyPair();
        KeyPair untrusted = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", untrusted.getPrivate())
                .sign(userClaims().build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(trusted, "ruoyi-gateway").verify(token, "hotel-order"));
    }

    @Test
    void rejectsUserContextMissingTenantId() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().tenantId(null).build());

        assertThrows(HotelContextVerificationException.class,
                () -> verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-order"));
    }

    @Test
    void allowsServiceContextWithoutUserOrTenant() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        HotelContextClaims claims = HotelContextClaims.builder()
                .version(1)
                .issuer("hotel-platform")
                .audience("hotel-order")
                .origin("hotel-platform")
                .principalType(PrincipalType.SERVICE)
                .traceId("trace-service")
                .issuedAt(NOW)
                .expiresAt(NOW + 120)
                .build();
        String token = new HotelContextSigner("hotel-platform", "platform-1", keyPair.getPrivate())
                .sign(claims);
        HotelContextKeyRegistry registry = new HotelContextKeyRegistry(List.of(
                new HotelContextKey("platform-1", "hotel-platform", keyPair.getPublic())));

        HotelContextClaims verified = new HotelContextVerifier(registry).verify(token, "hotel-order");
        assertEquals(PrincipalType.SERVICE, verified.principalType());
        assertEquals("trace-service", verified.traceId());
    }

    @Test
    void signsAndVerifiesPlatformPermissionsAndKeepsLegacyTokensReadable() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        HotelContextClaims platform = userClaims()
                .principalType(PrincipalType.PLATFORM)
                .tenantId(null)
                .membershipId(null)
                .permissions(Set.of("platform:config:read", "platform:city:read"))
                .build();

        String token = signer.sign(platform);
        JsonNode payload = MAPPER.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertEquals(2, payload.get("permissions").size());

        HotelContextClaims verified = verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-order");
        assertEquals(Set.of("platform:config:read", "platform:city:read"), verified.permissions());
        assertTrue(verified.hasPermission("platform:config:read"));
        assertFalse(verified.hasPermission("platform:config:update"));

        String legacyToken = signer.sign(userClaims().build());
        HotelContextClaims legacy = verifier(keyPair, "ruoyi-gateway").verify(legacyToken, "hotel-order");
        assertTrue(legacy.permissions().isEmpty());
        assertFalse(legacy.hasPermission("platform:config:read"));
    }

    @Test
    void wildcardPermissionGrantMatchesExplicitPlatformPermission() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        HotelContextClaims admin = userClaims()
                .principalType(PrincipalType.PLATFORM)
                .tenantId(null)
                .membershipId(null)
                .permissions(Set.of("*:*:*"))
                .build();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate()).sign(admin);

        HotelContextClaims verified = verifier(keyPair, "ruoyi-gateway").verify(token, "hotel-order");
        assertTrue(verified.hasPermission("platform:city:status"));
    }

    @Test
    void rejectsMalformedPermissionsClaim() throws Exception
    {
        KeyPair keyPair = newKeyPair();
        String token = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate())
                .sign(userClaims().build());
        String[] parts = token.split("\\.");
        ObjectNode payload = (ObjectNode) MAPPER.readTree(Base64.getUrlDecoder().decode(parts[1]));
        payload.put("permissions", "platform:config:read");
        String malformedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MAPPER.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8));

        assertThrows(HotelContextVerificationException.class, () -> verifier(keyPair, "ruoyi-gateway")
                .verify(parts[0] + "." + malformedPayload + "." + parts[2], "hotel-order"));
    }
}

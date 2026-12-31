package com.ruoyi.common.core.tenant;

import java.security.PrivateKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;

/**
 * 签发内部上下文 JWS（EdDSA/Ed25519）。
 */
public final class HotelContextSigner
{
    public static final String TYPE = "hotel-context+jwt";

    private final String issuer;
    private final String keyId;
    private final PrivateKey privateKey;

    public HotelContextSigner(String issuer, String keyId, PrivateKey privateKey)
    {
        this.issuer = Objects.requireNonNull(issuer, "issuer");
        this.keyId = Objects.requireNonNull(keyId, "keyId");
        this.privateKey = Objects.requireNonNull(privateKey, "privateKey");
    }

    public String getIssuer()
    {
        return issuer;
    }

    public String getKeyId()
    {
        return keyId;
    }

    public String sign(HotelContextClaims claims)
    {
        Objects.requireNonNull(claims, "claims");
        if (!issuer.equals(claims.issuer()))
        {
            throw new IllegalArgumentException("Hotel context issuer must match the signer");
        }
        if (claims.issuedAt() <= 0 || claims.expiresAt() <= 0)
        {
            throw new IllegalArgumentException("Hotel context issuedAt/expiresAt must be positive");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", claims.issuer());
        putIfNotNull(payload, "aud", claims.audience());
        putIfNotNull(payload, "origin", claims.origin());
        payload.put("ver", claims.version());
        putIfNotNull(payload, "principalType",
                claims.principalType() == null ? null : claims.principalType().name());
        putIfNotNull(payload, "tenantId", claims.tenantId());
        putIfNotNull(payload, "membershipId", claims.membershipId());
        putIfNotNull(payload, "userId", claims.userId());
        putIfNotNull(payload, "traceId", claims.traceId());
        putIfNotNull(payload, "scope", scopeMap(claims.scope()));
        putIfNotNull(payload, "clientSource", claims.clientSource());
        if (!claims.permissions().isEmpty())
        {
            payload.put("permissions", new ArrayList<>(claims.permissions()));
        }
        payload.put("iat", Date.from(Instant.ofEpochSecond(claims.issuedAt())));
        payload.put("exp", Date.from(Instant.ofEpochSecond(claims.expiresAt())));

        JwtBuilder builder = Jwts.builder()
                .header().type(TYPE).keyId(keyId).and()
                .claims(payload)
                .signWith(privateKey, Jwts.SIG.EdDSA);
        return builder.compact();
    }

    private static Map<String, Object> scopeMap(TenantScope scope)
    {
        if (scope == null)
        {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", scope.type());
        map.put("merchantIds", scope.merchantIds());
        map.put("storeIds", scope.storeIds());
        return map;
    }

    private static void putIfNotNull(Map<String, Object> target, String key, Object value)
    {
        if (value != null)
        {
            target.put(key, value);
        }
    }
}

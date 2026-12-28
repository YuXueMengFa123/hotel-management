package com.ruoyi.common.core.event;

import java.security.PrivateKey;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import io.jsonwebtoken.Jwts;

/**
 * 在发布时对领域事件 JSON 计算 EdDSA JWS 信封。
 */
public final class HotelEventSigner
{
    public static final String TYPE = "hotel-event+jwt";

    private final String issuer;
    private final String keyId;
    private final PrivateKey privateKey;

    public HotelEventSigner(String issuer, String keyId, PrivateKey privateKey)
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

    public String sign(HotelEvent event)
    {
        Objects.requireNonNull(event, "event");
        if (!issuer.equals(event.sourceService()))
        {
            throw new IllegalArgumentException("Event sourceService must match the signer");
        }
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", issuer);
        claims.put("sourceService", event.sourceService());
        claims.put("eventId", event.eventId());
        claims.put("eventType", event.eventType());
        claims.put("eventVersion", event.eventVersion());
        claims.put("occurredAt", event.occurredAt());
        claims.put("traceId", event.traceId());
        if (event.tenantId() != null)
        {
            claims.put("tenantId", event.tenantId());
        }
        claims.put("platformEvent", event.platformEvent());
        claims.put("aggregateType", event.aggregateType());
        claims.put("aggregateId", event.aggregateId());
        claims.put("payload", event.payload());
        claims.put("iat", Date.from(Instant.now()));
        return Jwts.builder()
                .header().type(TYPE).keyId(keyId).and()
                .claims(claims)
                .signWith(privateKey, Jwts.SIG.EdDSA)
                .compact();
    }
}

package com.ruoyi.common.core.event;

import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/**
 * 校验领域事件 JWS、来源服务白名单和事件类型白名单，并还原已签名的事件字段。
 */
public final class HotelEventVerifier
{
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HotelContextKeyRegistry registry;
    private final Set<String> allowedSources;
    private final Map<String, Set<String>> allowedEventTypes;

    public HotelEventVerifier(HotelContextKeyRegistry registry, Collection<String> allowedSources,
            Map<String, ? extends Collection<String>> allowedEventTypes)
    {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.allowedSources = allowedSources == null ? Set.of()
                : Set.copyOf(allowedSources.stream().filter(Objects::nonNull).toList());
        Map<String, Set<String>> types = new LinkedHashMap<>();
        if (allowedEventTypes != null)
        {
            allowedEventTypes.forEach((source, values) -> {
                if (source != null && values != null)
                {
                    types.put(source, Set.copyOf(values.stream().filter(Objects::nonNull).toList()));
                }
            });
        }
        this.allowedEventTypes = Collections.unmodifiableMap(types);
    }

    public HotelEvent verify(String token)
    {
        if (token == null || token.isBlank())
        {
            throw new HotelEventVerificationException("Event token is missing");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3)
        {
            throw new HotelEventVerificationException("Event token is malformed");
        }
        JsonNode header = parseHeader(parts[0]);
        if (!"EdDSA".equals(text(header, "alg")))
        {
            throw new HotelEventVerificationException("Unsupported event algorithm");
        }
        if (!HotelEventSigner.TYPE.equals(text(header, "typ")))
        {
            throw new HotelEventVerificationException("Unsupported event type header");
        }
        HotelContextKey key = registry.findByKeyId(text(header, "kid"));
        if (key == null)
        {
            throw new HotelEventVerificationException("Unknown event key id");
        }

        Claims claims = parseClaims(token, key);
        String issuer = claims.getIssuer();
        String source = text(claims, "sourceService");
        if (!Objects.equals(issuer, key.issuer()) || !Objects.equals(source, issuer))
        {
            throw new HotelEventVerificationException("Event source does not match signing key");
        }
        if (!allowedSources.contains(source))
        {
            throw new HotelEventVerificationException("Event source is not allowed");
        }
        String eventType = text(claims, "eventType");
        Set<String> eventTypes = allowedEventTypes.get(source);
        if (eventTypes == null || !eventTypes.contains(eventType))
        {
            throw new HotelEventVerificationException("Event type is not allowed for source");
        }

        String eventId = required(claims, "eventId");
        int eventVersion = intClaim(claims, "eventVersion");
        if (eventVersion < 1)
        {
            throw new HotelEventVerificationException("Invalid eventVersion");
        }
        String occurredAt = required(claims, "occurredAt");
        try
        {
            Instant.parse(occurredAt);
        }
        catch (Exception e)
        {
            throw new HotelEventVerificationException("Invalid occurredAt", e);
        }
        String traceId = required(claims, "traceId");
        Long tenantId = longClaim(claims, "tenantId");
        boolean platformEvent = booleanClaim(claims, "platformEvent");
        if (tenantId == null && !platformEvent)
        {
            throw new HotelEventVerificationException("Platform-level event is not marked");
        }
        if (tenantId != null && platformEvent)
        {
            throw new HotelEventVerificationException("Tenant event has contradictory platform marker");
        }

        return new HotelEvent(eventId, eventType, eventVersion, occurredAt, traceId, tenantId, source,
                required(claims, "aggregateType"), required(claims, "aggregateId"), payload(claims), platformEvent);
    }

    private static JsonNode parseHeader(String encodedHeader)
    {
        try
        {
            return MAPPER.readTree(Base64.getUrlDecoder().decode(encodedHeader));
        }
        catch (Exception e)
        {
            throw new HotelEventVerificationException("Event header is malformed", e);
        }
    }

    private static Claims parseClaims(String token, HotelContextKey key)
    {
        try
        {
            return Jwts.parser()
                    .verifyWith(key.publicKey())
                    .clockSkewSeconds(30L)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        }
        catch (JwtException | IllegalArgumentException e)
        {
            throw new HotelEventVerificationException("Event signature or claims are invalid", e);
        }
    }

    private static Map<String, Object> payload(Claims claims)
    {
        Object value = claims.get("payload");
        if (!(value instanceof Map<?, ?> map))
        {
            throw new HotelEventVerificationException("Event payload is missing");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet())
        {
            payload.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return payload;
    }

    private static String text(Claims claims, String name)
    {
        Object value = claims.get(name);
        return value == null ? null : String.valueOf(value);
    }

    private static String required(Claims claims, String name)
    {
        String value = text(claims, name);
        if (value == null || value.isBlank())
        {
            throw new HotelEventVerificationException("Event " + name + " is missing");
        }
        return value;
    }

    private static int intClaim(Claims claims, String name)
    {
        Object value = claims.get(name);
        if (value instanceof Number number)
        {
            return number.intValue();
        }
        try
        {
            return Integer.parseInt(String.valueOf(value));
        }
        catch (Exception e)
        {
            throw new HotelEventVerificationException("Invalid event " + name, e);
        }
    }

    private static boolean booleanClaim(Claims claims, String name)
    {
        Object value = claims.get(name);
        if (value instanceof Boolean bool)
        {
            return bool;
        }
        if (value != null)
        {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new HotelEventVerificationException("Event " + name + " is missing");
    }

    private static Long longClaim(Claims claims, String name)
    {
        Object value = claims.get(name);
        if (value == null)
        {
            return null;
        }
        if (value instanceof Number number)
        {
            return number.longValue();
        }
        if (value instanceof String string && !string.isBlank())
        {
            try
            {
                return Long.parseLong(string);
            }
            catch (NumberFormatException e)
            {
                throw new HotelEventVerificationException("Invalid event " + name, e);
            }
        }
        throw new HotelEventVerificationException("Invalid event " + name);
    }

    private static String text(JsonNode node, String field)
    {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }
}

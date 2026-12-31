package com.ruoyi.common.core.tenant;

import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

/**
 * 校验内部上下文 JWS 并还原为声明。
 */
public final class HotelContextVerifier
{
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final long CLOCK_SKEW_SECONDS = 30L;

    private final HotelContextKeyRegistry registry;
    private final Set<String> allowedIssuers;

    public HotelContextVerifier(HotelContextKeyRegistry registry)
    {
        this(registry, Set.of());
    }

    public HotelContextVerifier(HotelContextKeyRegistry registry, Collection<String> allowedIssuers)
    {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.allowedIssuers = allowedIssuers == null ? Set.of()
                : Set.copyOf(allowedIssuers.stream().filter(Objects::nonNull).toList());
    }

    public HotelContextClaims verify(String token, String expectedAudience)
    {
        if (token == null || token.isBlank())
        {
            throw new HotelContextVerificationException("Hotel context token is missing");
        }
        if (expectedAudience == null || expectedAudience.isBlank())
        {
            throw new HotelContextVerificationException("Expected audience is missing");
        }

        String[] parts = token.split("\\.", -1);
        if (parts.length != 3)
        {
            throw new HotelContextVerificationException("Hotel context token is malformed");
        }

        JsonNode header = parseHeader(parts[0]);
        if (!"EdDSA".equals(text(header, "alg")))
        {
            throw new HotelContextVerificationException("Unsupported hotel context algorithm");
        }
        if (!HotelContextSigner.TYPE.equals(text(header, "typ")))
        {
            throw new HotelContextVerificationException("Unsupported hotel context type");
        }
        String keyId = text(header, "kid");
        HotelContextKey key = registry.findByKeyId(keyId);
        if (key == null)
        {
            throw new HotelContextVerificationException("Unknown hotel context key id");
        }

        Claims claims = parseClaims(token, key);
        if (!Objects.equals(claims.getIssuer(), key.issuer()))
        {
            throw new HotelContextVerificationException("Hotel context issuer does not match key");
        }
        if (!allowedIssuers.isEmpty() && !allowedIssuers.contains(claims.getIssuer()))
        {
            throw new HotelContextVerificationException("Hotel context issuer is not allowed");
        }
        Set<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(expectedAudience))
        {
            throw new HotelContextVerificationException("Hotel context audience mismatch");
        }
        if (claims.getExpiration() == null || claims.getIssuedAt() == null)
        {
            throw new HotelContextVerificationException("Hotel context time claims are missing");
        }

        Integer version = claims.get("ver", Integer.class);
        if (version == null || version != 1)
        {
            throw new HotelContextVerificationException("Unsupported hotel context version");
        }

        PrincipalType principalType = parsePrincipalType(claims.get("principalType", String.class));
        Long tenantId = longClaim(claims, "tenantId");
        Long membershipId = longClaim(claims, "membershipId");
        Long userId = longClaim(claims, "userId");
        String traceId = claims.get("traceId", String.class);
        if (traceId == null || traceId.isBlank())
        {
            throw new HotelContextVerificationException("Hotel context traceId is missing");
        }
        switch (principalType)
        {
            case USER:
                if (tenantId == null || membershipId == null || userId == null)
                {
                    throw new HotelContextVerificationException("User context requires tenant, membership and user");
                }
                break;
            case PLATFORM:
                if (userId == null)
                {
                    throw new HotelContextVerificationException("Platform context requires userId");
                }
                break;
            case SERVICE:
                break;
            default:
                throw new HotelContextVerificationException("Unsupported principal type");
        }

        TenantScope scope = parseScope(claims.get("scope"));

        return HotelContextClaims.builder()
                .version(version)
                .issuer(claims.getIssuer())
                .audience(expectedAudience)
                .origin(claims.get("origin", String.class))
                .principalType(principalType)
                .tenantId(tenantId)
                .membershipId(membershipId)
                .userId(userId)
                .traceId(traceId)
                .scope(scope)
                .clientSource(claims.get("clientSource", String.class))
                .permissions(permissions(claims.get("permissions")))
                .issuedAt(claims.getIssuedAt().getTime() / 1000)
                .expiresAt(claims.getExpiration().getTime() / 1000)
                .build();
    }

    private static JsonNode parseHeader(String encodedHeader)
    {
        try
        {
            return MAPPER.readTree(Base64.getUrlDecoder().decode(encodedHeader));
        }
        catch (Exception e)
        {
            throw new HotelContextVerificationException("Hotel context header is malformed", e);
        }
    }

    private static Claims parseClaims(String token, HotelContextKey key)
    {
        try
        {
            return Jwts.parser()
                    .verifyWith(key.publicKey())
                    .clockSkewSeconds(CLOCK_SKEW_SECONDS)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        }
        catch (JwtException | IllegalArgumentException e)
        {
            throw new HotelContextVerificationException("Hotel context signature or claims are invalid", e);
        }
    }

    private static String text(JsonNode node, String field)
    {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static PrincipalType parsePrincipalType(String value)
    {
        if (value == null || value.isBlank())
        {
            throw new HotelContextVerificationException("Hotel context principalType is missing");
        }
        try
        {
            return PrincipalType.valueOf(value);
        }
        catch (IllegalArgumentException e)
        {
            throw new HotelContextVerificationException("Unsupported hotel context principalType", e);
        }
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
                throw new HotelContextVerificationException("Invalid hotel context " + name, e);
            }
        }
        throw new HotelContextVerificationException("Invalid hotel context " + name);
    }

    private static TenantScope parseScope(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (!(value instanceof Map<?, ?> map))
        {
            throw new HotelContextVerificationException("Hotel context scope is invalid");
        }
        Object type = map.get("type");
        if (type == null || String.valueOf(type).isBlank())
        {
            throw new HotelContextVerificationException("Hotel context scope type is missing");
        }
        return new TenantScope(String.valueOf(type), longSet(map.get("merchantIds")),
                longSet(map.get("storeIds")));
    }

    private static Set<String> permissions(Object value)
    {
        if (value == null)
        {
            return Set.of();
        }
        if (!(value instanceof Collection<?> collection))
        {
            throw new HotelContextVerificationException("Hotel context permissions is invalid");
        }
        Set<String> result = new LinkedHashSet<>();
        for (Object item : collection)
        {
            if (!(item instanceof String permission) || permission.isBlank())
            {
                throw new HotelContextVerificationException("Hotel context permission is invalid");
            }
            result.add(permission);
        }
        return result;
    }

    private static Set<Long> longSet(Object value)
    {
        if (value == null)
        {
            return Set.of();
        }
        if (!(value instanceof Collection<?> collection))
        {
            throw new HotelContextVerificationException("Hotel context scope list is invalid");
        }
        Set<Long> result = new LinkedHashSet<>();
        for (Object item : collection)
        {
            if (item instanceof Number number)
            {
                result.add(number.longValue());
            }
            else if (item instanceof String string && !string.isBlank())
            {
                try
                {
                    result.add(Long.parseLong(string));
                }
                catch (NumberFormatException e)
                {
                    throw new HotelContextVerificationException("Invalid hotel context scope id", e);
                }
            }
            else
            {
                throw new HotelContextVerificationException("Invalid hotel context scope id");
            }
        }
        return result;
    }
}

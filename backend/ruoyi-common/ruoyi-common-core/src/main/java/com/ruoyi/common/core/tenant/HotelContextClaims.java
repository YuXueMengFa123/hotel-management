package com.ruoyi.common.core.tenant;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.ruoyi.common.core.constant.Constants;

/**
 * 已验签的内部上下文声明。
 */
public record HotelContextClaims(int version, String issuer, String audience, String origin,
        PrincipalType principalType, Long tenantId, Long membershipId, Long userId, String traceId,
        TenantScope scope, String clientSource, long issuedAt, long expiresAt, Set<String> permissions)
{
    public HotelContextClaims
    {
        permissions = permissions == null ? Set.of()
                : permissions.stream().filter(Objects::nonNull).map(String::trim)
                        .filter(permission -> !permission.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    public static Builder builder()
    {
        return new Builder();
    }

    public boolean hasPermission(String permission)
    {
        return permission != null && (permissions.contains(permission)
                || permissions.contains(Constants.ALL_PERMISSION));
    }

    public TenantContext toTenantContext()
    {
        return new TenantContext(principalType, tenantId, membershipId, userId, traceId, scope, clientSource,
                origin, expiresAt);
    }

    public static final class Builder
    {
        private int version = 1;
        private String issuer;
        private String audience;
        private String origin;
        private PrincipalType principalType;
        private Long tenantId;
        private Long membershipId;
        private Long userId;
        private String traceId;
        private TenantScope scope;
        private String clientSource;
        private long issuedAt;
        private long expiresAt;
        private Set<String> permissions = Set.of();

        public Builder version(int version)
        {
            this.version = version;
            return this;
        }

        public Builder issuer(String issuer)
        {
            this.issuer = issuer;
            return this;
        }

        public Builder audience(String audience)
        {
            this.audience = audience;
            return this;
        }

        public Builder origin(String origin)
        {
            this.origin = origin;
            return this;
        }

        public Builder principalType(PrincipalType principalType)
        {
            this.principalType = principalType;
            return this;
        }

        public Builder tenantId(Long tenantId)
        {
            this.tenantId = tenantId;
            return this;
        }

        public Builder membershipId(Long membershipId)
        {
            this.membershipId = membershipId;
            return this;
        }

        public Builder userId(Long userId)
        {
            this.userId = userId;
            return this;
        }

        public Builder traceId(String traceId)
        {
            this.traceId = traceId;
            return this;
        }

        public Builder scope(TenantScope scope)
        {
            this.scope = scope;
            return this;
        }

        public Builder clientSource(String clientSource)
        {
            this.clientSource = clientSource;
            return this;
        }

        public Builder issuedAt(long issuedAt)
        {
            this.issuedAt = issuedAt;
            return this;
        }

        public Builder expiresAt(long expiresAt)
        {
            this.expiresAt = expiresAt;
            return this;
        }

        public Builder permissions(Set<String> permissions)
        {
            this.permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
            return this;
        }

        public HotelContextClaims build()
        {
            return new HotelContextClaims(version, issuer, audience, origin, principalType, tenantId,
                    membershipId, userId, traceId, scope, clientSource, issuedAt, expiresAt, permissions);
        }
    }
}

package com.ruoyi.common.core.tenant;

/**
 * 业务线程当前请求的租户上下文。
 *
 * <p>{@code origin} 与 {@code expiresAt} 来自已验签的内部上下文声明，服务间重签时原样保留；
 * {@code expiresAt} 为 epoch 秒。</p>
 */
public record TenantContext(PrincipalType principalType, Long tenantId, Long membershipId, Long userId,
        String traceId, TenantScope scope, String clientSource, String origin, long expiresAt)
{
}

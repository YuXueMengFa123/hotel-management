package com.ruoyi.common.core.tenant;

/**
 * 业务线程当前请求的租户上下文。
 */
public record TenantContext(PrincipalType principalType, Long tenantId, Long membershipId, Long userId,
        String traceId, TenantScope scope, String clientSource)
{
}

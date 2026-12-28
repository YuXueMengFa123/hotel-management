package com.ruoyi.common.core.tenant;

import java.util.Objects;

/**
 * 租户/成员关系授权版本键。平台服务写，认证与网关只读。
 */
public final class TenantAuthzVersionKeys
{
    private TenantAuthzVersionKeys()
    {
    }

    public static String tenantVersionKey(Long tenantId)
    {
        Objects.requireNonNull(tenantId, "tenantId");
        return "hotel:tenant:" + tenantId + ":authz-version";
    }

    public static String membershipVersionKey(Long tenantId, Long membershipId)
    {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(membershipId, "membershipId");
        return "hotel:tenant:" + tenantId + ":membership:" + membershipId + ":authz-version";
    }
}

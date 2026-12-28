package com.ruoyi.common.core.tenant;

import java.util.Set;

/**
 * 服务端解析的商户/门店数据范围。
 */
public record TenantScope(String type, Set<Long> merchantIds, Set<Long> storeIds)
{
    public TenantScope
    {
        merchantIds = merchantIds == null ? Set.of() : Set.copyOf(merchantIds);
        storeIds = storeIds == null ? Set.of() : Set.copyOf(storeIds);
    }
}

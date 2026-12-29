package com.ruoyi.system.api.model;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 用户在指定租户内的商户/门店授权数据。
 *
 * <p>{@code merchantIds} 为员工商户归属与门店归属涉及的全部商户；{@code storeMerchantIds}
 * 仅包含存在门店授权的商户；{@code storeIds} 为门店授权。认证服务根据租户角色的
 * data_scope_type 决定最终写入会话的范围。</p>
 */
public class MerchantScopeData implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Set<Long> merchantIds = new LinkedHashSet<>();

    private Set<Long> storeMerchantIds = new LinkedHashSet<>();

    private Set<Long> storeIds = new LinkedHashSet<>();

    public Set<Long> getMerchantIds()
    {
        return merchantIds;
    }

    public void setMerchantIds(Set<Long> merchantIds)
    {
        this.merchantIds = merchantIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(merchantIds);
    }

    public Set<Long> getStoreMerchantIds()
    {
        return storeMerchantIds;
    }

    public void setStoreMerchantIds(Set<Long> storeMerchantIds)
    {
        this.storeMerchantIds = storeMerchantIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(storeMerchantIds);
    }

    public Set<Long> getStoreIds()
    {
        return storeIds;
    }

    public void setStoreIds(Set<Long> storeIds)
    {
        this.storeIds = storeIds == null ? new LinkedHashSet<>() : new LinkedHashSet<>(storeIds);
    }
}

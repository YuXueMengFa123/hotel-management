package com.ruoyi.hotel.merchant.repository;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.common.core.tenant.TenantJdbcTemplate;
import com.ruoyi.system.api.model.MerchantScopeData;

/**
 * 商户服务内部的用户数据范围查询。所有查询均经 TenantJdbcTemplate 校验显式 tenant_id 条件。
 */
@Repository
public class MerchantScopeRepository
{
    private static final String MERCHANT_SQL = """
            SELECT DISTINCT merchant_id
            FROM ht_merchant_user
            WHERE tenant_id = ? AND sys_user_id = ? AND employee_status = 'ACTIVE'
            """;

    private static final String STORE_SQL = """
            SELECT merchant_id, store_id
            FROM ht_store_user
            WHERE tenant_id = ? AND sys_user_id = ?
            """;

    private final TenantJdbcTemplate tenantJdbcTemplate;

    public MerchantScopeRepository(JdbcTemplate jdbcTemplate)
    {
        this.tenantJdbcTemplate = new TenantJdbcTemplate(jdbcTemplate);
    }

    public MerchantScopeData findUserScope(Long userId)
    {
        TenantContext context = TenantContextHolder.require();
        Long tenantId = context.tenantId();
        if (tenantId == null)
        {
            throw new IllegalStateException("商户范围查询缺少租户上下文");
        }

        Set<Long> merchantIds = new LinkedHashSet<>(tenantJdbcTemplate.query(MERCHANT_SQL,
                (rs, rowNum) -> rs.getLong(1), tenantId, userId));
        List<StoreAssignment> storeAssignments = tenantJdbcTemplate.query(STORE_SQL,
                (rs, rowNum) -> new StoreAssignment(rs.getLong(1), rs.getLong(2)), tenantId, userId);
        Set<Long> storeMerchantIds = new LinkedHashSet<>();
        Set<Long> storeIds = new LinkedHashSet<>();
        for (StoreAssignment assignment : storeAssignments)
        {
            storeMerchantIds.add(assignment.merchantId());
            storeIds.add(assignment.storeId());
        }
        merchantIds.addAll(storeMerchantIds);

        MerchantScopeData scope = new MerchantScopeData();
        scope.setMerchantIds(merchantIds);
        scope.setStoreMerchantIds(storeMerchantIds);
        scope.setStoreIds(storeIds);
        return scope;
    }

    public record StoreAssignment(Long merchantId, Long storeId)
    {
    }
}

package com.ruoyi.hotel.platform.service;

import java.util.Date;

/**
 * 平台级跨租户只读摘要，不包含成员、角色或任何业务表数据。
 */
public record TenantSummaryView(Long id, String tenantNo, String tenantName, String tenantType,
        String tenantStatus, String initStatus, Long defaultMerchantId, Date expireTime, Long version)
{
}

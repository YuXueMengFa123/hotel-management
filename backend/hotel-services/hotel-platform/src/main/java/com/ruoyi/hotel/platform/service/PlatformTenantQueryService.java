package com.ruoyi.hotel.platform.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.hotel.platform.repository.PlatformMembershipRepository;

/**
 * 平台级租户只读查询；仅允许 PLATFORM 上下文，并同步写入成功/失败审计。
 */
@Service
public class PlatformTenantQueryService
{
    private final PlatformMembershipRepository repository;
    private final PlatformAuditService auditService;

    public PlatformTenantQueryService(PlatformMembershipRepository repository, PlatformAuditService auditService)
    {
        this.repository = repository;
        this.auditService = auditService;
    }

    public TenantSummaryView getTenant(Long tenantId, HotelContextClaims claims)
    {
        if (tenantId == null || tenantId <= 0)
        {
            throw new ServiceException("tenantId must be positive", HttpStatus.BAD_REQUEST);
        }
        TenantSummaryView view = repository.findTenantSummary(tenantId);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("tenantIdReason", "平台级跨租户操作没有单一当前租户");
        detail.put("targetTenantId", tenantId);
        detail.put("event", "PLATFORM_TENANT_READ");
        if (view == null)
        {
            detail.put("reason", "租户不存在");
            auditService.record(null, claims.userId(), "USER", "PLATFORM_CROSS_TENANT", "READ",
                    String.valueOf(tenantId), "FAILURE", claims.traceId(), detail);
            throw new ServiceException("租户不存在", HttpStatus.NOT_FOUND);
        }
        detail.put("tenantNo", view.tenantNo());
        detail.put("tenantStatus", view.tenantStatus());
        auditService.record(null, claims.userId(), "USER", "PLATFORM_CROSS_TENANT", "READ",
                String.valueOf(tenantId), "SUCCESS", claims.traceId(), detail);
        return view;
    }
}

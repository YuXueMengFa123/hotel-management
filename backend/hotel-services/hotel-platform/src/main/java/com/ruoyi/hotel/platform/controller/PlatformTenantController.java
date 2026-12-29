package com.ruoyi.hotel.platform.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.service.PlatformAuditService;
import com.ruoyi.hotel.platform.service.PlatformTenantQueryService;
import com.ruoyi.hotel.platform.service.TenantSummaryView;

/**
 * 平台级跨租户只读入口。网关仅在用户拥有 hotel:platform:cross-tenant 时签发 PLATFORM 上下文。
 */
@RestController
@RequestMapping("/platform/tenants")
public class PlatformTenantController
{
    private static final String AUDIENCE = "hotel-platform";

    private final HotelContextVerifier verifier;
    private final PlatformTenantQueryService queryService;
    private final PlatformAuditService auditService;

    public PlatformTenantController(HotelContextVerifier verifier, PlatformTenantQueryService queryService,
            PlatformAuditService auditService)
    {
        this.verifier = verifier;
        this.queryService = queryService;
        this.auditService = auditService;
    }

    @GetMapping("/{tenantId}")
    public R<TenantSummaryView> getTenant(@PathVariable("tenantId") Long tenantId,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims = null;
        try
        {
            claims = verifier.verify(hotelContext, AUDIENCE);
        }
        catch (HotelContextVerificationException e)
        {
            claims = null;
        }
        if (claims == null || claims.principalType() != PrincipalType.PLATFORM)
        {
            Long operatorId = claims == null ? null : claims.userId();
            String traceId = claims == null ? null : claims.traceId();
            try
            {
                auditService.recordDenied(operatorId, traceId, "/platform/tenants/" + tenantId,
                        "仅允许平台级跨租户上下文");
            }
            catch (ServiceException e)
            {
                return R.fail(HttpStatus.SERVICE_UNAVAILABLE, "审计写入失败");
            }
            return R.fail(HttpStatus.FORBIDDEN, "仅允许平台级跨租户上下文");
        }
        try
        {
            return R.ok(queryService.getTenant(tenantId, claims));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }
}

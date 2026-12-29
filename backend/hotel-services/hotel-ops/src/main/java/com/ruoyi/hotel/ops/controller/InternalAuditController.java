package com.ruoyi.hotel.ops.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.ops.service.AuditService;

/**
 * 内部审计写入入口：仅接受 aud=hotel-ops 的服务上下文。
 */
@RestController
@RequestMapping("/internal/audit")
public class InternalAuditController
{
    private static final String AUDIENCE = "hotel-ops";

    private final HotelContextVerifier verifier;
    private final AuditService auditService;

    public InternalAuditController(HotelContextVerifier verifier, AuditService auditService)
    {
        this.verifier = verifier;
        this.auditService = auditService;
    }

    @PostMapping("/events")
    public R<Long> record(@RequestBody AuditEvent event,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        try
        {
            HotelContextClaims claims = verifier.verify(hotelContext, AUDIENCE);
            if (claims.principalType() != PrincipalType.SERVICE)
            {
                return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
            }
        }
        catch (HotelContextVerificationException e)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        try
        {
            return R.ok(auditService.record(event));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }
}

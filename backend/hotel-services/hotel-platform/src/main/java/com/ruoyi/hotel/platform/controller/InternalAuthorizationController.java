package com.ruoyi.hotel.platform.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.service.PlatformAuthorizationService;

/**
 * 平台内部状态变更入口：仅接受 aud=hotel-platform 的 SERVICE 上下文，不对外暴露。
 */
@RestController
@RequestMapping("/internal")
public class InternalAuthorizationController
{
    private static final String AUDIENCE = "hotel-platform";

    private final HotelContextVerifier verifier;
    private final PlatformAuthorizationService authorizationService;

    public InternalAuthorizationController(HotelContextVerifier verifier,
            PlatformAuthorizationService authorizationService)
    {
        this.verifier = verifier;
        this.authorizationService = authorizationService;
    }

    @PutMapping("/tenant/{tenantId}/status")
    public R<String> updateTenantStatus(@PathVariable("tenantId") Long tenantId,
            @RequestParam("status") String status,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims = verifyService(hotelContext);
        if (claims == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        try
        {
            return R.ok(authorizationService.updateTenantStatus(tenantId, status, claims.traceId(),
                    claims.userId()));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }

    @PutMapping("/tenant/{tenantId}/membership/{membershipId}/status")
    public R<String> updateMembershipStatus(@PathVariable("tenantId") Long tenantId,
            @PathVariable("membershipId") Long membershipId, @RequestParam("status") String status,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims = verifyService(hotelContext);
        if (claims == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        try
        {
            return R.ok(authorizationService.updateMembershipStatus(tenantId, membershipId, status,
                    claims.traceId(), claims.userId()));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }

    @PostMapping("/tenant/{tenantId}/membership/{membershipId}/role")
    public R<String> grantMembershipRole(@PathVariable("tenantId") Long tenantId,
            @PathVariable("membershipId") Long membershipId, @RequestParam("roleId") Long roleId,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims = verifyService(hotelContext);
        if (claims == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        try
        {
            return R.ok(authorizationService.grantMembershipRole(tenantId, membershipId, roleId,
                    claims.traceId(), claims.userId()));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }

    @DeleteMapping("/tenant/{tenantId}/membership/{membershipId}/role/{roleId}")
    public R<String> revokeMembershipRole(@PathVariable("tenantId") Long tenantId,
            @PathVariable("membershipId") Long membershipId, @PathVariable("roleId") Long roleId,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims = verifyService(hotelContext);
        if (claims == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        try
        {
            return R.ok(authorizationService.revokeMembershipRole(tenantId, membershipId, roleId,
                    claims.traceId(), claims.userId()));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }

    private HotelContextClaims verifyService(String hotelContext)
    {
        try
        {
            HotelContextClaims claims = verifier.verify(hotelContext, AUDIENCE);
            return claims.principalType() == PrincipalType.SERVICE ? claims : null;
        }
        catch (HotelContextVerificationException e)
        {
            return null;
        }
    }
}

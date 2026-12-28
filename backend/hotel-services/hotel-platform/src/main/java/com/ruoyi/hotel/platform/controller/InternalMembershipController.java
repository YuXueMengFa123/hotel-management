package com.ruoyi.hotel.platform.controller;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.service.PlatformMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 仅供认证服务通过内部 SERVICE 上下文查询，禁止经网关对外暴露。
 */
@RestController
@RequestMapping("/internal/membership")
public class InternalMembershipController
{
    private static final String AUDIENCE = "hotel-platform";

    private final HotelContextVerifier verifier;
    private final PlatformMembershipService membershipService;

    public InternalMembershipController(HotelContextVerifier verifier,
            PlatformMembershipService membershipService)
    {
        this.verifier = verifier;
        this.membershipService = membershipService;
    }

    @GetMapping("/user/{userId}")
    public R<List<TenantMembership>> listUserMemberships(@PathVariable("userId") Long userId,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims;
        try
        {
            claims = verifier.verify(hotelContext, AUDIENCE);
        }
        catch (HotelContextVerificationException e)
        {
            return R.fail(HttpStatus.FORBIDDEN, "内部调用上下文无效");
        }
        if (claims.principalType() != PrincipalType.SERVICE)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        return R.ok(membershipService.listUserMemberships(userId));
    }
}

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
import com.ruoyi.hotel.platform.service.TenantRoleService;
import com.ruoyi.hotel.platform.service.TenantRoleView;

/**
 * 租户用户只读路径，仅返回当前已验签租户下的角色；不得经内部服务上下文读取。
 */
@RestController
@RequestMapping("/tenant/role")
public class TenantRoleController
{
    private static final String AUDIENCE = "hotel-platform";

    private final HotelContextVerifier verifier;
    private final TenantRoleService roleService;

    public TenantRoleController(HotelContextVerifier verifier, TenantRoleService roleService)
    {
        this.verifier = verifier;
        this.roleService = roleService;
    }

    @GetMapping("/{roleId}")
    public R<TenantRoleView> findRole(@PathVariable("roleId") Long roleId,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        HotelContextClaims claims;
        try
        {
            claims = verifier.verify(hotelContext, AUDIENCE);
        }
        catch (HotelContextVerificationException e)
        {
            return R.fail(HttpStatus.FORBIDDEN, "租户上下文无效");
        }
        if (claims.principalType() != PrincipalType.USER || claims.tenantId() == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许租户用户调用");
        }
        try
        {
            return R.ok(com.ruoyi.common.core.tenant.TenantContextHolder.callWith(claims.toTenantContext(),
                    () -> roleService.findRole(roleId)));
        }
        catch (ServiceException e)
        {
            return R.fail(e.getCode() == null ? HttpStatus.BAD_REQUEST : e.getCode(), e.getMessage());
        }
    }
}

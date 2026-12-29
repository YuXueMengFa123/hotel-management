package com.ruoyi.hotel.merchant.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.hotel.merchant.repository.MerchantScopeRepository;
import com.ruoyi.system.api.model.MerchantScopeData;

/**
 * 仅供认证服务通过内部 SERVICE 上下文查询，禁止经网关对外暴露。
 */
@RestController
@RequestMapping("/internal/merchant-scope")
public class MerchantScopeController
{
    private final MerchantScopeRepository scopeRepository;

    public MerchantScopeController(MerchantScopeRepository scopeRepository)
    {
        this.scopeRepository = scopeRepository;
    }

    @GetMapping("/user/{userId}")
    public R<MerchantScopeData> getUserScope(@PathVariable("userId") Long userId)
    {
        TenantContext context = TenantContextHolder.get();
        if (context == null || context.principalType() != PrincipalType.SERVICE
                || context.tenantId() == null || context.membershipId() == null || context.userId() == null)
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份在租户上下文内调用");
        }
        if (userId == null || userId <= 0)
        {
            return R.fail(HttpStatus.BAD_REQUEST, "用户ID无效");
        }
        // 成员有效性由受信任的认证服务在签发上下文前校验；这里强制路径用户与上下文用户一致。
        if (!context.userId().equals(userId))
        {
            return R.fail(HttpStatus.FORBIDDEN, "用户身份与租户上下文不一致");
        }
        return R.ok(scopeRepository.findUserScope(context.userId()));
    }
}

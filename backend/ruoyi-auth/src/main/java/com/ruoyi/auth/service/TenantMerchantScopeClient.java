package com.ruoyi.auth.service;

import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.system.api.RemoteMerchantScopeService;
import com.ruoyi.system.api.model.MerchantScopeData;

/**
 * 调用商户服务内部的用户数据范围查询接口。
 *
 * <p>仅以显式 SERVICE 上下文（携带已校验的租户、成员关系与用户）调用，
 * 由 Feign 拦截器按目标服务 audience 重签 JWS；失败一律关闭登录/切换。</p>
 */
@Component
public class TenantMerchantScopeClient
{
    private final RemoteMerchantScopeService remoteMerchantScopeService;

    private final HotelContextSigner signer;

    @Autowired
    public TenantMerchantScopeClient(RemoteMerchantScopeService remoteMerchantScopeService,
            ObjectProvider<HotelContextSigner> signerProvider)
    {
        this(remoteMerchantScopeService, signerProvider.getIfAvailable());
    }

    TenantMerchantScopeClient(RemoteMerchantScopeService remoteMerchantScopeService,
            HotelContextSigner signer)
    {
        this.remoteMerchantScopeService = remoteMerchantScopeService;
        this.signer = signer;
    }

    public MerchantScopeData getUserScope(Long tenantId, Long membershipId, Long userId)
    {
        if (tenantId == null || membershipId == null || userId == null)
        {
            throw new ServiceException("查询商户数据范围缺少租户上下文", 400);
        }
        if (signer == null)
        {
            throw new ServiceException("租户上下文签发器未配置", 503);
        }

        long now = Instant.now().getEpochSecond();
        TenantContext serviceContext = new TenantContext(PrincipalType.SERVICE, tenantId,
                membershipId, userId, UUID.randomUUID().toString(), null, "ruoyi-auth",
                signer.getIssuer(), now + 60);
        R<MerchantScopeData> result;
        try
        {
            result = TenantContextHolder.callWith(serviceContext,
                    () -> remoteMerchantScopeService.getUserScope(userId));
        }
        catch (RuntimeException e)
        {
            throw new ServiceException("查询商户数据范围失败", 503);
        }
        if (result == null || result.getCode() != R.SUCCESS || result.getData() == null)
        {
            String message = result == null || result.getMsg() == null
                    ? "查询商户数据范围失败" : result.getMsg();
            throw new ServiceException(message, 503);
        }
        return result.getData();
    }
}

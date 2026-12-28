package com.ruoyi.auth.service;

import java.time.Instant;
import java.util.List;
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
import com.ruoyi.system.api.RemoteMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 调用平台成员关系服务的内部客户端。每次请求以显式 SERVICE 上下文交给 Feign 拦截器重签。
 */
@Component
public class TenantMembershipClient
{
    private final RemoteMembershipService remoteMembershipService;

    private final HotelContextSigner signer;

    @Autowired
    public TenantMembershipClient(RemoteMembershipService remoteMembershipService,
            ObjectProvider<HotelContextSigner> signerProvider)
    {
        this(remoteMembershipService, signerProvider.getIfAvailable());
    }

    TenantMembershipClient(RemoteMembershipService remoteMembershipService, HotelContextSigner signer)
    {
        this.remoteMembershipService = remoteMembershipService;
        this.signer = signer;
    }

    public List<TenantMembership> listUserMemberships(Long userId)
    {
        if (userId == null)
        {
            throw new ServiceException("用户ID不能为空", 400);
        }
        if (signer == null)
        {
            throw new ServiceException("租户上下文签发器未配置", 503);
        }

        long now = Instant.now().getEpochSecond();
        TenantContext serviceContext = new TenantContext(PrincipalType.SERVICE, null, null, null,
                UUID.randomUUID().toString(), null, "ruoyi-auth", signer.getIssuer(), now + 60);
        R<List<TenantMembership>> result;
        try
        {
            result = TenantContextHolder.callWith(serviceContext,
                    () -> remoteMembershipService.listUserMemberships(userId));
        }
        catch (RuntimeException e)
        {
            throw new ServiceException("查询租户成员关系失败", 503);
        }
        if (result == null || result.getCode() != R.SUCCESS)
        {
            String message = result == null || result.getMsg() == null
                    ? "查询租户成员关系失败" : result.getMsg();
            throw new ServiceException(message, 503);
        }
        return result.getData() == null ? List.of() : result.getData();
    }
}

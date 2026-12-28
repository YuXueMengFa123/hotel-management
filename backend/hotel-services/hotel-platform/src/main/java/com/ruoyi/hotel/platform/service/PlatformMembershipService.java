package com.ruoyi.hotel.platform.service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.stereotype.Service;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.hotel.platform.repository.PlatformMembershipRepository;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 返回用户可用的租户成员关系；授权版本键缺失时失败关闭。
 */
@Service
public class PlatformMembershipService
{
    private static final String ACTIVE = "ACTIVE";

    private final PlatformMembershipRepository repository;
    private final TenantAuthzVersionService versionService;

    public PlatformMembershipService(PlatformMembershipRepository repository,
            TenantAuthzVersionService versionService)
    {
        this.repository = repository;
        this.versionService = versionService;
    }

    public List<TenantMembership> listUserMemberships(Long userId)
    {
        List<TenantMembership> valid = new ArrayList<>();
        for (TenantMembership membership : repository.findByUserId(userId))
        {
            if (!isValid(membership))
            {
                continue;
            }
            Long tenantVersion = versionService.getTenantVersion(membership.getTenantId());
            Long membershipVersion = versionService.getMembershipVersion(membership.getTenantId(),
                    membership.getMembershipId());
            if (tenantVersion == null || membershipVersion == null
                    || tenantVersion <= 0 || membershipVersion <= 0)
            {
                throw new IllegalStateException("Tenant authorization version is missing for membership "
                        + membership.getMembershipId());
            }
            membership.setTenantVersion(tenantVersion);
            membership.setMembershipVersion(membershipVersion);
            valid.add(membership);
        }
        return valid;
    }

    private boolean isValid(TenantMembership membership)
    {
        if (!ACTIVE.equals(membership.getMembershipStatus())
                || !ACTIVE.equals(membership.getTenantStatus()))
        {
            return false;
        }
        Date expireTime = membership.getExpireTime();
        if (expireTime != null && !expireTime.after(new Date()))
        {
            return false;
        }
        if (membership.getRoles() == null || membership.getRoles().isEmpty())
        {
            return false;
        }
        return membership.getDataScopeType() != null
                && !membership.getDataScopeType().isBlank();
    }
}

package com.ruoyi.auth.service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.system.api.model.LoginUser;
import com.ruoyi.system.api.model.MerchantScopeData;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 登录选择与租户切换的会话状态机。
 */
@Component
public class TenantSessionService
{
    private static final String ACTIVE = "ACTIVE";

    private static final String ALL_MERCHANT = "ALL_MERCHANT";

    private static final String ASSIGNED_MERCHANT = "ASSIGNED_MERCHANT";

    private static final String ASSIGNED_STORE = "ASSIGNED_STORE";

    private final TenantMembershipClient membershipClient;

    private final TenantAuthzVersionService versionService;

    private final TenantMerchantScopeClient merchantScopeClient;

    @Autowired
    public TenantSessionService(TenantMembershipClient membershipClient,
            TenantAuthzVersionService versionService, TenantMerchantScopeClient merchantScopeClient)
    {
        this.membershipClient = membershipClient;
        this.versionService = versionService;
        this.merchantScopeClient = merchantScopeClient;
    }

    /**
     * 登录时加载可用租户并应用选择。未显式选择时仅在只有一个有效租户时自动选中。
     */
    public LoginUser applyLoginSelection(LoginUser userInfo, Long tenantId, Long membershipId)
    {
        if (userInfo == null)
        {
            throw new ServiceException("登录用户信息缺失", 401);
        }
        validateSelectorPair(tenantId, membershipId);
        resolveUserId(userInfo);
        List<TenantMembership> available = loadValidMemberships(userInfo.getUserid());
        userInfo.setAvailableTenants(available);

        TenantMembership selected = null;
        if (tenantId != null)
        {
            selected = find(available, tenantId, membershipId);
            if (selected == null)
            {
                throw new ServiceException("所选租户或成员关系无效", 403);
            }
        }
        else if (available.size() == 1)
        {
            selected = available.get(0);
        }

        if (selected == null)
        {
            clearCurrentTenant(userInfo);
        }
        else
        {
            applyMembership(userInfo, selected);
        }
        return userInfo;
    }

    /**
     * 切换租户。失败时不得修改原会话；成功后由控制器创建新 token 并删除旧 token。
     */
    public void switchTenant(LoginUser loginUser, Long tenantId, Long membershipId)
    {
        if (loginUser == null || loginUser.getUserid() == null)
        {
            throw new ServiceException("登录状态已过期", 401);
        }
        validateSelectorPair(tenantId, membershipId);
        if (tenantId == null)
        {
            throw new ServiceException("租户ID和成员关系ID必须同时提供", 400);
        }

        verifyCurrentContextVersion(loginUser);
        List<TenantMembership> available = loadValidMemberships(loginUser.getUserid());
        TenantMembership target = find(available, tenantId, membershipId);
        if (target == null)
        {
            throw new ServiceException("目标租户或成员关系无效", 403);
        }
        applyMembership(loginUser, target);
        loginUser.setAvailableTenants(available);
    }

    private void validateSelectorPair(Long tenantId, Long membershipId)
    {
        if ((tenantId == null) != (membershipId == null))
        {
            throw new ServiceException("租户ID和成员关系ID必须同时提供", 400);
        }
    }

    /**
     * 用户信息接口返回的 LoginUser 可能只填充 sysUser，登录解析成员关系前补齐用户ID。
     */
    private void resolveUserId(LoginUser userInfo)
    {
        if (userInfo.getUserid() == null && userInfo.getSysUser() != null)
        {
            userInfo.setUserid(userInfo.getSysUser().getUserId());
        }
    }

    private List<TenantMembership> loadValidMemberships(Long userId)
    {
        List<TenantMembership> memberships = membershipClient.listUserMemberships(userId);
        List<TenantMembership> available = new ArrayList<>();
        for (TenantMembership membership : memberships)
        {
            if (!isActive(membership))
            {
                continue;
            }
            Long tenantVersion = readTenantVersion(membership.getTenantId());
            Long membershipVersion = readMembershipVersion(membership.getTenantId(),
                    membership.getMembershipId());
            if (tenantVersion == null || membershipVersion == null)
            {
                throw new ServiceException("租户授权版本缺失", 401);
            }
            if (!tenantVersion.equals(membership.getTenantVersion())
                    || !membershipVersion.equals(membership.getMembershipVersion()))
            {
                throw new ServiceException("租户授权版本已失效", 401);
            }
            available.add(membership);
        }
        return List.copyOf(available);
    }

    private boolean isActive(TenantMembership membership)
    {
        if (membership == null || membership.getTenantId() == null
                || membership.getMembershipId() == null)
        {
            return false;
        }
        if (!ACTIVE.equals(membership.getTenantStatus())
                || !ACTIVE.equals(membership.getMembershipStatus()))
        {
            return false;
        }
        if (membership.getExpireTime() != null
                && !membership.getExpireTime().after(new Date()))
        {
            return false;
        }
        if (membership.getRoles() == null || membership.getRoles().isEmpty())
        {
            return false;
        }
        return isSupportedScope(membership.getDataScopeType());
    }

    private boolean isSupportedScope(String dataScopeType)
    {
        return ALL_MERCHANT.equals(dataScopeType)
                || ASSIGNED_MERCHANT.equals(dataScopeType)
                || ASSIGNED_STORE.equals(dataScopeType);
    }

    private void verifyCurrentContextVersion(LoginUser loginUser)
    {
        boolean hasAnyCurrent = loginUser.getTenantId() != null
                || loginUser.getMembershipId() != null
                || loginUser.getTenantVersion() != null
                || loginUser.getMembershipVersion() != null;
        if (!hasAnyCurrent)
        {
            return;
        }
        if (loginUser.getTenantId() == null || loginUser.getMembershipId() == null
                || loginUser.getTenantVersion() == null
                || loginUser.getMembershipVersion() == null)
        {
            throw new ServiceException("当前租户上下文不完整", 401);
        }
        Long currentTenantVersion = readTenantVersion(loginUser.getTenantId());
        Long currentMembershipVersion = readMembershipVersion(loginUser.getTenantId(),
                loginUser.getMembershipId());
        if (!Objects.equals(currentTenantVersion, loginUser.getTenantVersion())
                || !Objects.equals(currentMembershipVersion, loginUser.getMembershipVersion()))
        {
            throw new ServiceException("当前租户授权已失效", 401);
        }
    }

    private Long readTenantVersion(Long tenantId)
    {
        try
        {
            return versionService.getTenantVersion(tenantId);
        }
        catch (RuntimeException e)
        {
            throw new ServiceException("读取租户授权版本失败", 503);
        }
    }

    private Long readMembershipVersion(Long tenantId, Long membershipId)
    {
        try
        {
            return versionService.getMembershipVersion(tenantId, membershipId);
        }
        catch (RuntimeException e)
        {
            throw new ServiceException("读取租户授权版本失败", 503);
        }
    }

    private TenantMembership find(List<TenantMembership> memberships, Long tenantId,
            Long membershipId)
    {
        for (TenantMembership membership : memberships)
        {
            if (Objects.equals(membership.getTenantId(), tenantId)
                    && Objects.equals(membership.getMembershipId(), membershipId))
            {
                return membership;
            }
        }
        return null;
    }

    private void applyMembership(LoginUser loginUser, TenantMembership membership)
    {
        String dataScopeType = membership.getDataScopeType();
        if (!isSupportedScope(dataScopeType))
        {
            throw new ServiceException("不支持的数据范围类型", 403);
        }

        Set<Long> scopeMerchantIds = Set.of();
        Set<Long> scopeStoreIds = Set.of();
        if (ASSIGNED_MERCHANT.equals(dataScopeType) || ASSIGNED_STORE.equals(dataScopeType))
        {
            MerchantScopeData scope = merchantScopeClient.getUserScope(membership.getTenantId(),
                    membership.getMembershipId(), loginUser.getUserid());
            if (ASSIGNED_MERCHANT.equals(dataScopeType))
            {
                scopeMerchantIds = copyIds(scope.getMerchantIds());
            }
            else
            {
                scopeMerchantIds = copyIds(scope.getStoreMerchantIds());
                scopeStoreIds = copyIds(scope.getStoreIds());
            }
        }

        // 范围查询成功后才写入会话，失败时不修改原租户上下文。
        loginUser.setTenantId(membership.getTenantId());
        loginUser.setMembershipId(membership.getMembershipId());
        loginUser.setTenantVersion(membership.getTenantVersion());
        loginUser.setMembershipVersion(membership.getMembershipVersion());
        loginUser.setTenantName(membership.getTenantName());
        loginUser.setScopeType(dataScopeType);
        loginUser.setScopeMerchantIds(scopeMerchantIds);
        loginUser.setScopeStoreIds(scopeStoreIds);
        loginUser.setTenantRoles(Set.copyOf(membership.getRoles()));
        loginUser.setTenantPermissions(membership.getPermissions() == null ? Set.of()
                : Set.copyOf(membership.getPermissions()));
    }

    private void clearCurrentTenant(LoginUser loginUser)
    {
        loginUser.setTenantId(null);
        loginUser.setMembershipId(null);
        loginUser.setTenantVersion(null);
        loginUser.setMembershipVersion(null);
        loginUser.setTenantName(null);
        loginUser.setScopeType(null);
        loginUser.setScopeMerchantIds(null);
        loginUser.setScopeStoreIds(null);
        loginUser.setTenantRoles(Set.of());
        loginUser.setTenantPermissions(Set.of());
    }

    private Set<Long> copyIds(Set<Long> ids)
    {
        return ids == null ? Set.of() : Set.copyOf(ids);
    }
}

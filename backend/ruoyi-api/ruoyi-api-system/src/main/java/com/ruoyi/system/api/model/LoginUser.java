package com.ruoyi.system.api.model;

import java.io.Serializable;
import java.util.List;
import java.util.Set;
import com.ruoyi.system.api.domain.SysUser;

/**
 * 用户信息
 *
 * @author ruoyi
 */
public class LoginUser implements Serializable
{
    private static final long serialVersionUID = 1L;

    /**
     * 用户唯一标识
     */
    private String token;

    /**
     * 用户名id
     */
    private Long userid;

    /**
     * 用户名
     */
    private String username;

    /**
     * 登录时间
     */
    private Long loginTime;

    /**
     * 过期时间
     */
    private Long expireTime;

    /**
     * 登录IP地址
     */
    private String ipaddr;

    /**
     * 当前租户ID
     */
    private Long tenantId;

    /**
     * 当前租户成员关系ID
     */
    private Long membershipId;

    /**
     * 租户上下文版本
     */
    private Long tenantVersion;

    /**
     * 成员关系上下文版本
     */
    private Long membershipVersion;

    /**
     * 当前租户名称
     */
    private String tenantName;

    /**
     * 当前租户的数据范围类型
     */
    private String scopeType;

    /**
     * 当前租户授权的商户ID
     */
    private Set<Long> scopeMerchantIds;

    /**
     * 当前租户授权的门店ID
     */
    private Set<Long> scopeStoreIds;

    /**
     * 用户可选择的租户成员关系列表
     */
    private List<TenantMembership> availableTenants;

    /**
     * 当前租户角色（来自 Membership，不等同于若依系统角色）
     */
    private Set<String> tenantRoles;

    /**
     * 当前租户权限（来自 Membership，不等同于若依系统权限）
     */
    private Set<String> tenantPermissions;

    /**
     * 权限列表
     */
    private Set<String> permissions;

    /**
     * 角色列表
     */
    private Set<String> roles;

    /**
     * 用户信息
     */
    private SysUser sysUser;

    public String getToken()
    {
        return token;
    }

    public void setToken(String token)
    {
        this.token = token;
    }

    public Long getUserid()
    {
        return userid;
    }

    public void setUserid(Long userid)
    {
        this.userid = userid;
    }

    public String getUsername()
    {
        return username;
    }

    public void setUsername(String username)
    {
        this.username = username;
    }

    public Long getLoginTime()
    {
        return loginTime;
    }

    public void setLoginTime(Long loginTime)
    {
        this.loginTime = loginTime;
    }

    public Long getExpireTime()
    {
        return expireTime;
    }

    public void setExpireTime(Long expireTime)
    {
        this.expireTime = expireTime;
    }

    public String getIpaddr()
    {
        return ipaddr;
    }

    public void setIpaddr(String ipaddr)
    {
        this.ipaddr = ipaddr;
    }

    public Long getTenantId()
    {
        return tenantId;
    }

    public void setTenantId(Long tenantId)
    {
        this.tenantId = tenantId;
    }

    public Long getMembershipId()
    {
        return membershipId;
    }

    public void setMembershipId(Long membershipId)
    {
        this.membershipId = membershipId;
    }

    public Long getTenantVersion()
    {
        return tenantVersion;
    }

    public void setTenantVersion(Long tenantVersion)
    {
        this.tenantVersion = tenantVersion;
    }

    public Long getMembershipVersion()
    {
        return membershipVersion;
    }

    public void setMembershipVersion(Long membershipVersion)
    {
        this.membershipVersion = membershipVersion;
    }

    public String getTenantName()
    {
        return tenantName;
    }

    public void setTenantName(String tenantName)
    {
        this.tenantName = tenantName;
    }

    public String getScopeType()
    {
        return scopeType;
    }

    public void setScopeType(String scopeType)
    {
        this.scopeType = scopeType;
    }

    public Set<Long> getScopeMerchantIds()
    {
        return scopeMerchantIds;
    }

    public void setScopeMerchantIds(Set<Long> scopeMerchantIds)
    {
        this.scopeMerchantIds = scopeMerchantIds;
    }

    public Set<Long> getScopeStoreIds()
    {
        return scopeStoreIds;
    }

    public void setScopeStoreIds(Set<Long> scopeStoreIds)
    {
        this.scopeStoreIds = scopeStoreIds;
    }

    public List<TenantMembership> getAvailableTenants()
    {
        return availableTenants;
    }

    public void setAvailableTenants(List<TenantMembership> availableTenants)
    {
        this.availableTenants = availableTenants;
    }

    public Set<String> getTenantRoles()
    {
        return tenantRoles;
    }

    public void setTenantRoles(Set<String> tenantRoles)
    {
        this.tenantRoles = tenantRoles;
    }

    public Set<String> getTenantPermissions()
    {
        return tenantPermissions;
    }

    public void setTenantPermissions(Set<String> tenantPermissions)
    {
        this.tenantPermissions = tenantPermissions;
    }

    public Set<String> getPermissions()
    {
        return permissions;
    }

    public void setPermissions(Set<String> permissions)
    {
        this.permissions = permissions;
    }

    public Set<String> getRoles()
    {
        return roles;
    }

    public void setRoles(Set<String> roles)
    {
        this.roles = roles;
    }

    public SysUser getSysUser()
    {
        return sysUser;
    }

    public void setSysUser(SysUser sysUser)
    {
        this.sysUser = sysUser;
    }
}

package com.ruoyi.system.api.model;

import java.io.Serializable;
import java.util.Date;
import java.util.Set;

/**
 * 用户在租户内的有效成员关系及当前授权范围。
 */
public class TenantMembership implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long membershipId;

    private Long tenantId;

    private String tenantNo;

    private String tenantName;

    private String tenantType;

    private String tenantStatus;

    private String membershipStatus;

    private Boolean owner;

    private Long tenantVersion;

    private Long membershipVersion;

    private Date expireTime;

    private Set<String> roles;

    private Set<String> permissions;

    private String dataScopeType;

    private Set<Long> merchantIds;

    private Set<Long> storeIds;

    public Long getMembershipId()
    {
        return membershipId;
    }

    public void setMembershipId(Long membershipId)
    {
        this.membershipId = membershipId;
    }

    public Long getTenantId()
    {
        return tenantId;
    }

    public void setTenantId(Long tenantId)
    {
        this.tenantId = tenantId;
    }

    public String getTenantNo()
    {
        return tenantNo;
    }

    public void setTenantNo(String tenantNo)
    {
        this.tenantNo = tenantNo;
    }

    public String getTenantName()
    {
        return tenantName;
    }

    public void setTenantName(String tenantName)
    {
        this.tenantName = tenantName;
    }

    public String getTenantType()
    {
        return tenantType;
    }

    public void setTenantType(String tenantType)
    {
        this.tenantType = tenantType;
    }

    public String getTenantStatus()
    {
        return tenantStatus;
    }

    public void setTenantStatus(String tenantStatus)
    {
        this.tenantStatus = tenantStatus;
    }

    public String getMembershipStatus()
    {
        return membershipStatus;
    }

    public void setMembershipStatus(String membershipStatus)
    {
        this.membershipStatus = membershipStatus;
    }

    public Boolean getOwner()
    {
        return owner;
    }

    public void setOwner(Boolean owner)
    {
        this.owner = owner;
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

    public Date getExpireTime()
    {
        return expireTime;
    }

    public void setExpireTime(Date expireTime)
    {
        this.expireTime = expireTime;
    }

    public Set<String> getRoles()
    {
        return roles;
    }

    public void setRoles(Set<String> roles)
    {
        this.roles = roles;
    }

    public Set<String> getPermissions()
    {
        return permissions;
    }

    public void setPermissions(Set<String> permissions)
    {
        this.permissions = permissions;
    }

    public String getDataScopeType()
    {
        return dataScopeType;
    }

    public void setDataScopeType(String dataScopeType)
    {
        this.dataScopeType = dataScopeType;
    }

    public Set<Long> getMerchantIds()
    {
        return merchantIds;
    }

    public void setMerchantIds(Set<Long> merchantIds)
    {
        this.merchantIds = merchantIds;
    }

    public Set<Long> getStoreIds()
    {
        return storeIds;
    }

    public void setStoreIds(Set<Long> storeIds)
    {
        this.storeIds = storeIds;
    }
}

package com.ruoyi.auth.form;

/**
 * 租户切换选择器。租户ID与成员关系ID必须同时提供。
 */
public class TenantSwitchBody
{
    private Long tenantId;

    private Long membershipId;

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
}

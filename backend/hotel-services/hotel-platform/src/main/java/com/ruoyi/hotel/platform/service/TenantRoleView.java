package com.ruoyi.hotel.platform.service;

import java.util.List;

/**
 * 当前登录租户可读取的角色及权限；tenantId 由已验签租户上下文确定。
 */
public record TenantRoleView(Long id, Long tenantId, String roleCode, String roleName, String dataScopeType,
        boolean enabled, List<String> permissions)
{
}

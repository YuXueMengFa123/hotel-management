package com.ruoyi.hotel.platform.service;

import org.springframework.stereotype.Service;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.hotel.platform.repository.TenantRoleRepository;

/**
 * 租户角色只读服务。角色可见性完全由当前已验签租户上下文决定。
 */
@Service
public class TenantRoleService
{
    private final TenantRoleRepository repository;

    public TenantRoleService(TenantRoleRepository repository)
    {
        this.repository = repository;
    }

    public TenantRoleView findRole(Long roleId)
    {
        if (roleId == null || roleId <= 0)
        {
            throw new ServiceException("roleId must be positive", HttpStatus.BAD_REQUEST);
        }
        TenantRoleView role = repository.findById(roleId);
        if (role == null)
        {
            throw new ServiceException("角色不存在", HttpStatus.NOT_FOUND);
        }
        return role;
    }
}

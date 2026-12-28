package com.ruoyi.system.api;

import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.constant.ServiceNameConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.system.api.factory.RemoteMembershipFallbackFactory;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 平台租户成员关系查询服务。
 */
@FeignClient(contextId = "remoteMembershipService", value = ServiceNameConstants.HOTEL_PLATFORM,
        fallbackFactory = RemoteMembershipFallbackFactory.class)
public interface RemoteMembershipService
{
    /**
     * 查询用户所有租户成员关系，包含当前有效角色、权限与授权版本。
     */
    @GetMapping("/internal/membership/user/{userId}")
    R<List<TenantMembership>> listUserMemberships(@PathVariable("userId") Long userId,
            @RequestHeader(SecurityConstants.HOTEL_CONTEXT) String hotelContext);
}

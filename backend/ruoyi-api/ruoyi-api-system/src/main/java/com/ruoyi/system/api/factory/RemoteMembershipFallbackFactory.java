package com.ruoyi.system.api.factory;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.system.api.RemoteMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 平台成员关系服务降级。失败时返回失败结果，由调用方失败关闭。
 */
@Component
public class RemoteMembershipFallbackFactory implements FallbackFactory<RemoteMembershipService>
{
    private static final Logger log = LoggerFactory.getLogger(RemoteMembershipFallbackFactory.class);

    @Override
    public RemoteMembershipService create(Throwable throwable)
    {
        log.error("平台成员关系服务调用失败:{}", throwable.getMessage());
        return new RemoteMembershipService()
        {
            @Override
            public R<List<TenantMembership>> listUserMemberships(Long userId, String hotelContext)
            {
                return R.fail("查询租户成员关系失败:" + throwable.getMessage());
            }
        };
    }
}

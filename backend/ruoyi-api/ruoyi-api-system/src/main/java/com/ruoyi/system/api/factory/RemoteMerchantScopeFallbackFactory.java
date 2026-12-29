package com.ruoyi.system.api.factory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.system.api.RemoteMerchantScopeService;
import com.ruoyi.system.api.model.MerchantScopeData;

/**
 * 商户数据范围服务降级。失败时返回失败结果，由调用方失败关闭。
 */
@Component
public class RemoteMerchantScopeFallbackFactory implements FallbackFactory<RemoteMerchantScopeService>
{
    private static final Logger log = LoggerFactory.getLogger(RemoteMerchantScopeFallbackFactory.class);

    @Override
    public RemoteMerchantScopeService create(Throwable throwable)
    {
        log.error("商户数据范围服务调用失败:{}", throwable.getMessage());
        return new RemoteMerchantScopeService()
        {
            @Override
            public R<MerchantScopeData> getUserScope(Long userId)
            {
                return R.fail("查询商户数据范围失败:" + throwable.getMessage());
            }
        };
    }
}

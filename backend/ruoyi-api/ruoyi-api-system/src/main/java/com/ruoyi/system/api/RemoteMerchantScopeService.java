package com.ruoyi.system.api;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.ruoyi.common.core.constant.ServiceNameConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.system.api.factory.RemoteMerchantScopeFallbackFactory;
import com.ruoyi.system.api.model.MerchantScopeData;

/**
 * 商户服务内部的用户数据范围查询接口。
 */
@FeignClient(contextId = "remoteMerchantScopeService", value = ServiceNameConstants.HOTEL_MERCHANT,
        fallbackFactory = RemoteMerchantScopeFallbackFactory.class)
public interface RemoteMerchantScopeService
{
    /**
     * 查询用户在当前可信租户上下文内的商户/门店授权数据。
     */
    @GetMapping("/internal/merchant-scope/user/{userId}")
    R<MerchantScopeData> getUserScope(@PathVariable("userId") Long userId);
}

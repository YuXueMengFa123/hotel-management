package com.ruoyi.common.core.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.tenant.HotelContextFeignInterceptor;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import feign.RequestInterceptor;

/**
 * 装配内部上下文 Feign 传播拦截器。无签发器时仍注册，存在上下文时失败关闭。
 */
@AutoConfiguration(after = HotelContextSecurityAutoConfiguration.class)
@ConditionalOnClass(RequestInterceptor.class)
public class HotelContextFeignAutoConfiguration
{
    @Bean
    public RequestInterceptor hotelContextFeignInterceptor(ObjectProvider<HotelContextSigner> signerProvider)
    {
        return new HotelContextFeignInterceptor(signerProvider::getIfAvailable);
    }
}

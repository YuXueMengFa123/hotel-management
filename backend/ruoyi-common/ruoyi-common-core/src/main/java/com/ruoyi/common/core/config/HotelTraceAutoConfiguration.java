package com.ruoyi.common.core.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.infra.HotelTraceFilter;

/**
 * 酒店服务链路追踪自动配置。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class HotelTraceAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    public HotelTraceFilter hotelTraceFilter()
    {
        return new HotelTraceFilter();
    }
}

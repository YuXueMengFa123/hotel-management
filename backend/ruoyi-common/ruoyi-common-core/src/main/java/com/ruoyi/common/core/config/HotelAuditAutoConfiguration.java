package com.ruoyi.common.core.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.tenant.HotelContextSigner;

/**
 * 审计写入客户端装配；未启用时业务服务不会被强制依赖 hotel-ops。
 */
@AutoConfiguration
@EnableConfigurationProperties(HotelAuditProperties.class)
public class HotelAuditAutoConfiguration
{
    @Bean
    @ConditionalOnProperty(prefix = "hotel.audit", name = "enabled", havingValue = "true")
    public HotelAuditClient hotelAuditClient(HotelAuditProperties properties,
            ObjectProvider<HotelContextSigner> signerProvider)
    {
        return new HotelAuditClient(properties.getUrl(), signerProvider.getIfAvailable());
    }
}

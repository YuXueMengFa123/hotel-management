package com.ruoyi.common.core.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.event.HotelEventSigner;
import com.ruoyi.common.core.event.HotelEventVerifier;
import com.ruoyi.common.core.tenant.HotelContextKeyFactory;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;

/**
 * 装配领域事件签名器与验签器；验签来源和事件类型必须显式配置，默认拒绝。
 */
@AutoConfiguration
@EnableConfigurationProperties({ HotelContextProperties.class, HotelEventProperties.class })
public class HotelEventSecurityAutoConfiguration
{
    @Bean
    @ConditionalOnProperty(prefix = "hotel.context", name = { "issuer", "key-id", "private-key" })
    public HotelEventSigner hotelEventSigner(HotelContextProperties properties)
    {
        return new HotelEventSigner(properties.getIssuer(), properties.getKeyId(),
                HotelContextKeyFactory.privateKey(properties.getPrivateKey()));
    }

    @Bean
    public HotelEventVerifier hotelEventVerifier(HotelContextKeyRegistry registry,
            HotelEventProperties properties)
    {
        return new HotelEventVerifier(registry, properties.getAllowedSources(),
                properties.getAllowedEventTypes());
    }
}

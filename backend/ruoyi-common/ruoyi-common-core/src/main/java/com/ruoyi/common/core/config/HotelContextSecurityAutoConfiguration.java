package com.ruoyi.common.core.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyFactory;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.HotelContextVerifier;

/**
 * 装配内部酒店上下文的签发者与验签器。未配置密钥时只提供空的可信公钥集，验签失败关闭。
 */
@AutoConfiguration
@EnableConfigurationProperties(HotelContextProperties.class)
public class HotelContextSecurityAutoConfiguration
{
    @Bean
    @ConditionalOnProperty(prefix = "hotel.context", name = { "issuer", "key-id", "private-key" })
    public HotelContextSigner hotelContextSigner(HotelContextProperties properties)
    {
        return new HotelContextSigner(properties.getIssuer(), properties.getKeyId(),
                HotelContextKeyFactory.privateKey(properties.getPrivateKey()));
    }

    @Bean
    public HotelContextKeyRegistry hotelContextKeyRegistry(HotelContextProperties properties)
    {
        List<HotelContextKey> keys = new ArrayList<>();
        for (HotelContextProperties.TrustedKey trusted : properties.getTrustedKeys())
        {
            keys.add(new HotelContextKey(trusted.getKeyId(), trusted.getIssuer(),
                    HotelContextKeyFactory.publicKey(trusted.getPublicKey())));
        }
        return new HotelContextKeyRegistry(keys);
    }

    @Bean
    public HotelContextVerifier hotelContextVerifier(HotelContextKeyRegistry registry,
            HotelContextProperties properties)
    {
        return new HotelContextVerifier(registry, properties.getAllowedIssuers());
    }
}

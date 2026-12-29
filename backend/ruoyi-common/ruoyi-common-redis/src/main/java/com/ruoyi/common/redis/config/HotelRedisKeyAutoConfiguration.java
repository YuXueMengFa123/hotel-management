package com.ruoyi.common.redis.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 酒店 Redis 键与 TTL 约定的自动配置。
 */
@AutoConfiguration
@EnableConfigurationProperties(HotelRedisProperties.class)
public class HotelRedisKeyAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    public HotelRedisKeyFactory hotelRedisKeyFactory(HotelRedisProperties properties)
    {
        return new HotelRedisKeyFactory(properties);
    }
}

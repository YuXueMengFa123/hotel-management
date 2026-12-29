package com.ruoyi.common.redis.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.ruoyi.common.redis.service.HotelMqIdempotency;

/**
 * RocketMQ 消费幂等组件自动配置。
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnBean(StringRedisTemplate.class)
public class HotelMqIdempotencyAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    public HotelMqIdempotency hotelMqIdempotency(StringRedisTemplate redisTemplate,
            HotelRedisKeyFactory keyFactory, HotelRedisProperties properties)
    {
        return new HotelMqIdempotency(redisTemplate, keyFactory, properties);
    }
}

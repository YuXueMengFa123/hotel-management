package com.ruoyi.common.core.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import com.ruoyi.common.core.infra.RocketMQHealthIndicator;

/**
 * 酒店服务基础设施健康检查自动配置。
 */
@AutoConfiguration
@ConditionalOnClass(HealthIndicator.class)
public class HotelInfraHealthAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "rocketmq", name = "name-server")
    public RocketMQHealthIndicator rocketMQHealthIndicator(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${management.health.rocketmq.timeout-millis:1500}") int timeoutMillis)
    {
        return new RocketMQHealthIndicator(nameServer, timeoutMillis);
    }
}

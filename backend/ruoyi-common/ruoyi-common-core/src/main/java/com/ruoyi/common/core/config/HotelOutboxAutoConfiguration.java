package com.ruoyi.common.core.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.event.HotelEventSigner;
import com.ruoyi.common.core.outbox.HotelOutboxPublisher;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;
import com.ruoyi.common.core.outbox.HotelOutboxTransport;

/**
 * 公共本地 Outbox 装配。仓储默认启用；发布器需显式 hotel.outbox.publisher-enabled=true，
 * 并由接入服务提供 HotelOutboxTransport（如 RocketMQTemplate 封装）与 HotelEventSigner。
 */
@AutoConfiguration(after = { DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class })
@ConditionalOnClass(JdbcTemplate.class)
@EnableConfigurationProperties(HotelOutboxProperties.class)
public class HotelOutboxAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(JdbcTemplate.class)
    @ConditionalOnProperty(prefix = "hotel.outbox", name = "repository-enabled", havingValue = "true", matchIfMissing = true)
    public HotelOutboxRepository hotelOutboxRepository(JdbcTemplate jdbcTemplate,
            ObjectProvider<PlatformTransactionManager> transactionManager)
    {
        return new HotelOutboxRepository(jdbcTemplate, transactionManager.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(HotelOutboxRepository.class)
    @ConditionalOnProperty(prefix = "hotel.outbox", name = "publisher-enabled", havingValue = "true")
    public HotelOutboxPublisher hotelOutboxPublisher(HotelOutboxRepository outboxRepository,
            ObjectProvider<HotelEventSigner> eventSigner, ObjectProvider<HotelOutboxTransport> transport,
            ObjectMapper objectMapper, HotelOutboxProperties properties,
            @Value("${spring.application.name:hotel-service}") String sourceService)
    {
        return new HotelOutboxPublisher(outboxRepository, eventSigner, transport, objectMapper,
                properties.getTopic(), sourceService, properties.getBatchSize(), properties.getMaxRetries());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(prefix = "hotel.outbox", name = "publisher-enabled", havingValue = "true")
    static class SchedulingConfiguration
    {
    }
}

package com.ruoyi.common.core.config;

import org.apache.ibatis.plugin.Interceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import com.ruoyi.common.core.tenant.TenantSqlInterceptor;

/**
 * 装配酒店业务 MyBatis 租户 SQL 拦截器。无 MyBatis 的服务不受影响。
 */
@AutoConfiguration
@ConditionalOnClass(Interceptor.class)
@ConditionalOnProperty(prefix = "hotel.tenant", name = "interceptor-enabled", havingValue = "true",
        matchIfMissing = true)
public class HotelTenantDataAutoConfiguration
{
    @Bean
    @ConditionalOnMissingBean
    public TenantSqlInterceptor tenantSqlInterceptor()
    {
        return new TenantSqlInterceptor();
    }
}

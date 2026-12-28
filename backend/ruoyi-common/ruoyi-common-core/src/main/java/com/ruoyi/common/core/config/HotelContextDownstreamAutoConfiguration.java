package com.ruoyi.common.core.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import com.ruoyi.common.core.tenant.HotelContextFilter;
import com.ruoyi.common.core.tenant.HotelContextVerifier;

/**
 * 酒店服务下游入口上下文过滤器自动配置。仅当当前 Servlet 应用显式启用时生效。
 */
@AutoConfiguration(after = HotelContextSecurityAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(name = "jakarta.servlet.Filter")
@EnableConfigurationProperties(HotelContextProperties.class)
public class HotelContextDownstreamAutoConfiguration
{
    @Bean
    @ConditionalOnProperty(prefix = "hotel.context.downstream", name = "enabled", havingValue = "true")
    public FilterRegistrationBean<HotelContextFilter> hotelContextFilter(HotelContextVerifier verifier,
            HotelContextProperties properties, Environment environment)
    {
        String audience = environment.getProperty("spring.application.name");
        if (audience == null || audience.isBlank())
        {
            throw new IllegalStateException("spring.application.name 不能为空：无法确定租户上下文 audience");
        }
        HotelContextFilter filter = new HotelContextFilter(verifier, audience,
                properties.getDownstream().getPublicPaths());
        FilterRegistrationBean<HotelContextFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}

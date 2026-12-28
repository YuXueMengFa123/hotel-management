package com.ruoyi.common.core.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.ruoyi.common.core.utils.JwtUtils;

/**
 * 仅当环境提供 security.jwt.secret 时初始化 JWT 密钥；缺失时 JwtUtils 拒绝签发和解析。
 */
@AutoConfiguration
@EnableConfigurationProperties(JwtSecurityProperties.class)
@ConditionalOnProperty(prefix = "security.jwt", name = "secret")
public class JwtSecurityAutoConfiguration
{
    public JwtSecurityAutoConfiguration(JwtSecurityProperties properties)
    {
        JwtUtils.configure(properties.getSecret());
    }
}

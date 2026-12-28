package com.ruoyi.common.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 用户 JWT 签名配置。密钥必须由部署环境提供，不提供默认值。
 */
@ConfigurationProperties(prefix = "security.jwt")
public class JwtSecurityProperties
{
    private String secret;

    public String getSecret()
    {
        return secret;
    }

    public void setSecret(String secret)
    {
        this.secret = secret;
    }
}

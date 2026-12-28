package com.ruoyi.common.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 内部审计写入客户端配置。
 */
@ConfigurationProperties(prefix = "hotel.audit")
public class HotelAuditProperties
{
    private boolean enabled;

    private String url;

    public boolean isEnabled()
    {
        return enabled;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    public String getUrl()
    {
        return url;
    }

    public void setUrl(String url)
    {
        this.url = url;
    }
}

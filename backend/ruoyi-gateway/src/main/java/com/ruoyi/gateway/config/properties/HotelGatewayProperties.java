package com.ruoyi.gateway.config.properties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 酒店网关内部上下文签发配置。clientSource 只按路由映射注入，不读取客户端头。
 */
@Configuration
@ConfigurationProperties(prefix = "hotel.gateway")
public class HotelGatewayProperties
{
    /**
     * 默认渠道标识，可被 clientSources 按目标服务名覆盖。
     */
    private String clientSource = "ADMIN_WEB";

    /**
     * 用户上下文默认有效期（秒），成功签发后下一次请求仍会重新校验版本。
     */
    private long contextTtlSeconds = 120L;

    /**
     * 按目标服务名映射 clientSource。
     */
    private Map<String, String> clientSources = new LinkedHashMap<>();

    /**
     * 仅这些平台路径允许在用户拥有跨租户权限时签发 PLATFORM 上下文。
     */
    private List<String> platformPaths = new ArrayList<>();

    public String getClientSource()
    {
        return clientSource;
    }

    public void setClientSource(String clientSource)
    {
        this.clientSource = clientSource;
    }

    public long getContextTtlSeconds()
    {
        return contextTtlSeconds;
    }

    public void setContextTtlSeconds(long contextTtlSeconds)
    {
        this.contextTtlSeconds = contextTtlSeconds;
    }

    public Map<String, String> getClientSources()
    {
        return clientSources;
    }

    public void setClientSources(Map<String, String> clientSources)
    {
        this.clientSources = clientSources == null ? new LinkedHashMap<>() : clientSources;
    }

    public List<String> getPlatformPaths()
    {
        return platformPaths;
    }

    public void setPlatformPaths(List<String> platformPaths)
    {
        this.platformPaths = platformPaths == null ? new ArrayList<>() : platformPaths;
    }

    public String resolveClientSource(String audience)
    {
        String mapped = audience == null ? null : clientSources.get(audience);
        return mapped == null || mapped.isBlank() ? clientSource : mapped;
    }
}

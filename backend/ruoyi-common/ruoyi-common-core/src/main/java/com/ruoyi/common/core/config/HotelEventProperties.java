package com.ruoyi.common.core.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 领域事件签名来源与事件类型白名单。未配置时消费者拒绝全部事件（失败关闭）。
 */
@ConfigurationProperties(prefix = "hotel.event")
public class HotelEventProperties
{
    private List<String> allowedSources = new ArrayList<>();

    private Map<String, List<String>> allowedEventTypes = new LinkedHashMap<>();

    public List<String> getAllowedSources()
    {
        return allowedSources;
    }

    public void setAllowedSources(List<String> allowedSources)
    {
        this.allowedSources = allowedSources == null ? new ArrayList<>() : allowedSources;
    }

    public Map<String, List<String>> getAllowedEventTypes()
    {
        return allowedEventTypes;
    }

    public void setAllowedEventTypes(Map<String, List<String>> allowedEventTypes)
    {
        this.allowedEventTypes = allowedEventTypes == null ? new LinkedHashMap<>() : allowedEventTypes;
    }
}

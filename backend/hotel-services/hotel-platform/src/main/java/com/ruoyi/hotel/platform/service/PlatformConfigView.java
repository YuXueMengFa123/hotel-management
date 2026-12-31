package com.ruoyi.hotel.platform.service;

public record PlatformConfigView(String configKey, String configValue, String valueType, String description,
        long version, String updateTime)
{
}

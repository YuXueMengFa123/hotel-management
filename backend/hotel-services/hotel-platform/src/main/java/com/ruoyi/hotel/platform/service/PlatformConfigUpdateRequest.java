package com.ruoyi.hotel.platform.service;

public record PlatformConfigUpdateRequest(String configValue, Long version, String reason)
{
}

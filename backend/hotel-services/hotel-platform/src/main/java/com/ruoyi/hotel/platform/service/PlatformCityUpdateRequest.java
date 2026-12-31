package com.ruoyi.hotel.platform.service;

public record PlatformCityUpdateRequest(String cityCode, String cityName, String provinceCode, Integer sort,
        Long version)
{
}

package com.ruoyi.hotel.platform.service;

public record PlatformCityView(long id, String cityCode, String cityName, String provinceCode, int sort,
        String status, long version)
{
}

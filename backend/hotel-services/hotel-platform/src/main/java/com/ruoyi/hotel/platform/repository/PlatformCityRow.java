package com.ruoyi.hotel.platform.repository;

public record PlatformCityRow(long id, long parentId, String provinceCode, String cityCode, String cityName,
        int cityLevel, int sortNo, int status, long version, String updateTime)
{
}

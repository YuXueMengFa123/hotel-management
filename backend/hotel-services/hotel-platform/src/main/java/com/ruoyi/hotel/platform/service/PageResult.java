package com.ruoyi.hotel.platform.service;

import java.util.List;

public record PageResult<T>(List<T> list, long total, int pageNum, int pageSize)
{
}

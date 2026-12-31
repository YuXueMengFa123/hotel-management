package com.ruoyi.hotel.platform.service;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 平台全局表主键生成器。数据库主键为 BIGINT 且非自增，使用正数 63 位随机 ID。
 */
@Component
public class PlatformIdGenerator
{
    public long nextId()
    {
        long id;
        do
        {
            id = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        }
        while (id == 0L);
        return id;
    }
}

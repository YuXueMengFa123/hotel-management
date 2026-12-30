package com.ruoyi.common.redis.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * 酒店公共 Redis 键构造器：强制使用配置前缀，租户键必须提供合法租户 ID。
 */
public class HotelRedisKeyFactory
{
    private static final Pattern SAFE_SEGMENT = Pattern.compile("^[A-Za-z0-9_.:-]{1,128}$");
    private final HotelRedisProperties properties;

    public HotelRedisKeyFactory(HotelRedisProperties properties)
    {
        this.properties = properties;
        if (properties.getKeyPrefix() == null || !SAFE_SEGMENT.matcher(properties.getKeyPrefix()).matches())
        {
            throw new IllegalArgumentException("hotel.redis.key-prefix 非法");
        }
        if (properties.getDefaultTtl() == null || properties.getDefaultTtl().isZero()
                || properties.getDefaultTtl().isNegative())
        {
            throw new IllegalArgumentException("hotel.redis.default-ttl 必须大于 0");
        }
    }

    public String tenantKey(long tenantId, String category, String id)
    {
        if (tenantId <= 0)
        {
            throw new IllegalArgumentException("租户 ID 必须大于 0");
        }
        return properties.getKeyPrefix() + ":tenant:" + tenantId + ":" + segment(category) + ":" + segment(id);
    }

    public String globalKey(String category, String id)
    {
        return properties.getKeyPrefix() + ":global:" + segment(category) + ":" + segment(id);
    }

    public String hashedGlobalKey(String category, String rawId)
    {
        try
        {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawId.getBytes(StandardCharsets.UTF_8));
            return globalKey(category, HexFormat.of().formatHex(digest));
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public long defaultTtlSeconds()
    {
        return properties.getDefaultTtl().toSeconds();
    }

    private String segment(String value)
    {
        if (value == null || !SAFE_SEGMENT.matcher(value).matches())
        {
            throw new IllegalArgumentException("Redis 键片段非法");
        }
        return value;
    }
}

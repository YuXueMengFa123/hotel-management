package com.ruoyi.common.core.tenant;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可信内部上下文签发者公钥注册表。
 */
public final class HotelContextKeyRegistry
{
    private final Map<String, HotelContextKey> keys;

    public HotelContextKeyRegistry(Collection<HotelContextKey> keys)
    {
        Map<String, HotelContextKey> map = new LinkedHashMap<>();
        if (keys != null)
        {
            for (HotelContextKey key : keys)
            {
                if (map.put(key.keyId(), key) != null)
                {
                    throw new IllegalArgumentException("Duplicate hotel context key id: " + key.keyId());
                }
            }
        }
        this.keys = Collections.unmodifiableMap(map);
    }

    public HotelContextKey findByKeyId(String keyId)
    {
        return keyId == null ? null : keys.get(keyId);
    }
}

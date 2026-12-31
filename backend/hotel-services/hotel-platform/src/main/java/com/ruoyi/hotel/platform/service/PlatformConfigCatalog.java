package com.ruoyi.hotel.platform.service;

import java.util.List;
import java.util.Locale;

/**
 * 平台配置白名单与敏感键判定。敏感键永远不得进入列表、详情或错误响应。
 */
public final class PlatformConfigCatalog
{
    private static final List<String> ALLOWED_KEYS = List.of(
            "hotel.name",
            "hotel.timezone",
            "hotel.currency",
            "booking.orderEnabled",
            "booking.advanceDays",
            "booking.cancelHours",
            "booking.maxRoomsPerOrder",
            "booking.rules");

    private static final List<String> SENSITIVE_TOKENS = List.of(
            "secret", "token", "password", "passwd", "credential", "private", "dsn", "connection");

    private PlatformConfigCatalog()
    {
    }

    public static List<String> allowedKeys()
    {
        return ALLOWED_KEYS;
    }

    public static boolean isWhitelisted(String key)
    {
        return key != null && ALLOWED_KEYS.contains(key);
    }

    public static boolean isSensitive(String key)
    {
        if (key == null || key.isBlank())
        {
            return false;
        }
        String lower = key.toLowerCase(Locale.ROOT);
        for (String token : SENSITIVE_TOKENS)
        {
            if (lower.contains(token))
            {
                return true;
            }
        }
        return lower.endsWith("key") || lower.contains("key.") || lower.contains("_key") || lower.contains("-key");
    }
}

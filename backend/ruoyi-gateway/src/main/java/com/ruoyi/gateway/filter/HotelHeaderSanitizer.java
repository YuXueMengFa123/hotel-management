package com.ruoyi.gateway.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import com.ruoyi.common.core.constant.SecurityConstants;

/**
 * 移除客户端可伪造的内部上下文、租户和若依旧身份头。所有路径（含白名单）都必须先经过此清理。
 */
public final class HotelHeaderSanitizer
{
    private HotelHeaderSanitizer()
    {
    }

    public static ServerHttpRequest sanitize(ServerHttpRequest request)
    {
        return request.mutate().headers(HotelHeaderSanitizer::sanitize).build();
    }

    public static void sanitize(HttpHeaders headers)
    {
        List<String> toRemove = new ArrayList<>();
        for (String name : headers.keySet())
        {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith("x-hotel-")
                    || lower.startsWith("x-tenant-")
                    || lower.equals(SecurityConstants.FROM_SOURCE.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.USER_KEY.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.DETAILS_USER_ID.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.DETAILS_USERNAME.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.TENANT_ID.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.MEMBERSHIP_ID.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.TENANT_VERSION.toLowerCase(Locale.ROOT))
                    || lower.equals(SecurityConstants.MEMBERSHIP_VERSION.toLowerCase(Locale.ROOT)))
            {
                toRemove.add(name);
            }
        }
        for (String name : toRemove)
        {
            headers.remove(name);
        }
    }
}

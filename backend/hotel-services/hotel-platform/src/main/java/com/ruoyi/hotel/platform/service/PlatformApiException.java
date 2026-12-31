package com.ruoyi.hotel.platform.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台管理 API 的稳定业务错误。HTTP 语义由 code 字段表达，errorCode 放入响应 data。
 */
public class PlatformApiException extends RuntimeException
{
    private static final long serialVersionUID = 1L;

    private final int status;
    private final String errorCode;
    private final Map<String, Object> details;

    public PlatformApiException(int status, String errorCode, String message)
    {
        this(status, errorCode, message, null);
    }

    public PlatformApiException(int status, String errorCode, String message, Map<String, Object> details)
    {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.details = details == null ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    public int status()
    {
        return status;
    }

    public String errorCode()
    {
        return errorCode;
    }

    public Map<String, Object> details()
    {
        return details;
    }
}

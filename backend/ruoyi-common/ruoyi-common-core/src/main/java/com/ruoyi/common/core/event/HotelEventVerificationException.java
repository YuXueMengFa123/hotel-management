package com.ruoyi.common.core.event;

/**
 * 领域事件签名或来源校验失败。
 */
public class HotelEventVerificationException extends RuntimeException
{
    public HotelEventVerificationException(String message)
    {
        super(message);
    }

    public HotelEventVerificationException(String message, Throwable cause)
    {
        super(message, cause);
    }
}

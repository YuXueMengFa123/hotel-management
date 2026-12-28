package com.ruoyi.common.core.tenant;

/**
 * 内部上下文验签或字段校验失败。
 */
public class HotelContextVerificationException extends RuntimeException
{
    public HotelContextVerificationException(String message)
    {
        super(message);
    }

    public HotelContextVerificationException(String message, Throwable cause)
    {
        super(message, cause);
    }
}

package com.ruoyi.common.core.tenant;

/**
 * 租户数据隔离无法安全生效时抛出，默认拒绝执行。
 */
public class TenantIsolationException extends RuntimeException
{
    public TenantIsolationException(String message)
    {
        super(message);
    }

    public TenantIsolationException(String message, Throwable cause)
    {
        super(message, cause);
    }
}

package com.ruoyi.common.core.tenant;

/**
 * 当前线程的租户上下文持有器。跨线程/异步任务必须显式传递或恢复上下文。
 */
public final class TenantContextHolder
{
    private static final ThreadLocal<TenantContext> HOLDER = new ThreadLocal<>();

    private TenantContextHolder()
    {
    }

    public static void set(TenantContext context)
    {
        if (context == null)
        {
            HOLDER.remove();
        }
        else
        {
            HOLDER.set(context);
        }
    }

    public static TenantContext get()
    {
        return HOLDER.get();
    }

    public static TenantContext require()
    {
        TenantContext context = HOLDER.get();
        if (context == null)
        {
            throw new IllegalStateException("TenantContext is not set");
        }
        return context;
    }

    public static void clear()
    {
        HOLDER.remove();
    }
}

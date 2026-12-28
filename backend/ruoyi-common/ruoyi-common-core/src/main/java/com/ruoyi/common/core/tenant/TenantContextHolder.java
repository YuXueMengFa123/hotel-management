package com.ruoyi.common.core.tenant;

import java.util.Objects;
import java.util.function.Supplier;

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

    /**
     * 在当前线程显式恢复上下文并执行任务，结束后（含异常）恢复调用前上下文。
     * 用于定时任务、事件消费、回调等非 HTTP 入口，禁止依赖线程池自动传播。
     */
    public static void runWith(TenantContext context, Runnable task)
    {
        Objects.requireNonNull(task, "task");
        TenantContext previous = HOLDER.get();
        set(context);
        try
        {
            task.run();
        }
        finally
        {
            set(previous);
        }
    }

    /**
     * 在当前线程显式恢复上下文并执行有返回值的任务，结束后（含异常）恢复调用前上下文。
     */
    public static <T> T callWith(TenantContext context, Supplier<T> task)
    {
        Objects.requireNonNull(task, "task");
        TenantContext previous = HOLDER.get();
        set(context);
        try
        {
            return task.get();
        }
        finally
        {
            set(previous);
        }
    }
}

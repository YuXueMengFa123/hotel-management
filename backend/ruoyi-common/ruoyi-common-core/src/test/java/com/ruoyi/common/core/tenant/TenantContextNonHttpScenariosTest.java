package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 非 HTTP 场景的显式上下文恢复验证。
 *
 * 定时任务、导出、回调和重试必须由任务入口显式恢复上下文；这些用例通过
 * TenantContextHolder.runWith/callWith 验证不会依赖线程本地变量跨线程自动传播。
 */
class TenantContextNonHttpScenariosTest
{
    @AfterEach
    void clearAfterTest()
    {
        TenantContextHolder.clear();
    }

    @Test
    void scheduledTaskRestoresContextExplicitly() throws Exception
    {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try
        {
            TenantContext context = context(1001L, "trace-scheduled");
            Future<String> result = scheduler.schedule(
                    () -> TenantContextHolder.callWith(context,
                            () -> TenantContextHolder.require().traceId()),
                    1, TimeUnit.MILLISECONDS);

            assertEquals("trace-scheduled", result.get(5, TimeUnit.SECONDS));
            assertNull(TenantContextHolder.get());
        }
        finally
        {
            scheduler.shutdownNow();
        }
    }

    @Test
    void exportAndCallbackRestoreContextExplicitly() throws Exception
    {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try
        {
            TenantContext context = context(1002L, "trace-export-callback");

            String exported = pool.submit(() -> TenantContextHolder.callWith(context,
                    () -> "export:" + TenantContextHolder.require().tenantId())).get(5, TimeUnit.SECONDS);
            CompletableFuture<String> callback = CompletableFuture.supplyAsync(
                    () -> TenantContextHolder.callWith(context,
                            () -> "callback:" + TenantContextHolder.require().traceId()),
                    pool);

            assertEquals("export:1002", exported);
            assertEquals("callback:trace-export-callback", callback.get(5, TimeUnit.SECONDS));
            assertNull(pool.submit(TenantContextHolder::get).get(5, TimeUnit.SECONDS));
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    @Test
    void retryRestoresContextForEachAttempt() throws Exception
    {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try
        {
            TenantContext context = context(1003L, "trace-retry");
            AtomicInteger attempts = new AtomicInteger();
            Future<String> result = pool.submit(() -> {
                while (attempts.get() < 3)
                {
                    try
                    {
                        return TenantContextHolder.callWith(context, () -> {
                            if (attempts.incrementAndGet() < 3)
                            {
                                throw new IllegalStateException("retryable failure");
                            }
                            return TenantContextHolder.require().tenantId() + ":"
                                    + TenantContextHolder.require().traceId();
                        });
                    }
                    catch (IllegalStateException ignored)
                    {
                        assertNull(TenantContextHolder.get());
                    }
                }
                return "exhausted";
            });

            assertEquals("1003:trace-retry", result.get(5, TimeUnit.SECONDS));
            assertEquals(3, attempts.get());
            assertTrue(TenantContextHolder.get() == null);
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    private TenantContext context(Long tenantId, String traceId)
    {
        return new TenantContext(PrincipalType.USER, tenantId, tenantId + 1000, 7L,
                traceId, null, "ADMIN_WEB", "ruoyi-gateway", Long.MAX_VALUE);
    }
}

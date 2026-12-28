package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantContextHolderTest
{
    @AfterEach
    void clearAfterTest()
    {
        TenantContextHolder.clear();
    }

    @Test
    void storesAndClearsCurrentContext()
    {
        TenantContext context = new TenantContext(PrincipalType.USER, 1001L, 2001L, 3001L,
                "trace-1", null, "ADMIN_WEB", "ruoyi-gateway", 999L);

        TenantContextHolder.set(context);
        assertSame(context, TenantContextHolder.get());
        assertSame(context, TenantContextHolder.require());

        TenantContextHolder.clear();
        assertNull(TenantContextHolder.get());
    }

    @Test
    void requireFailsWhenNoContextIsSet()
    {
        assertThrows(IllegalStateException.class, TenantContextHolder::require);
    }

    @Test
    void runWithRestoresPreviousContextWhenTaskFails()
    {
        TenantContext previous = new TenantContext(PrincipalType.USER, 1001L, 2001L, 3001L,
                "trace-previous", null, "ADMIN_WEB", "ruoyi-gateway", 999L);
        TenantContext current = new TenantContext(PrincipalType.USER, 1002L, 2002L, 3002L,
                "trace-current", null, "ADMIN_WEB", "ruoyi-gateway", 999L);
        TenantContextHolder.set(previous);

        assertThrows(IllegalStateException.class, () -> TenantContextHolder.runWith(current, () -> {
            assertSame(current, TenantContextHolder.get());
            throw new IllegalStateException("task failed");
        }));
        assertSame(previous, TenantContextHolder.get());
    }

    @Test
    void callWithRestoresPreviousContextAndReturnsValue()
    {
        TenantContext previous = new TenantContext(PrincipalType.USER, 1001L, 2001L, 3001L,
                "trace-previous", null, "ADMIN_WEB", "ruoyi-gateway", 999L);
        TenantContext current = new TenantContext(PrincipalType.SERVICE, null, null, null,
                "trace-service", null, "ruoyi-auth", "ruoyi-auth", 999L);
        TenantContextHolder.set(previous);

        String result = TenantContextHolder.callWith(current, () -> TenantContextHolder.require().traceId());

        org.junit.jupiter.api.Assertions.assertEquals("trace-service", result);
        assertSame(previous, TenantContextHolder.get());
    }

    @Test
    void pooledThreadsDoNotLeakContextBetweenTasks() throws Exception
    {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try
        {
            TenantContext first = new TenantContext(PrincipalType.USER, 1001L, 2001L, 3001L,
                    "trace-pooled", null, "ADMIN_WEB", "ruoyi-gateway", 999L);

            pool.submit(() -> TenantContextHolder.runWith(first,
                    () -> assertSame(first, TenantContextHolder.get()))).get(5, TimeUnit.SECONDS);
            assertNull(pool.submit(TenantContextHolder::get).get(5, TimeUnit.SECONDS));

            Future<String> result = pool.submit(() -> TenantContextHolder.callWith(first,
                    () -> TenantContextHolder.require().traceId()));
            assertEquals("trace-pooled", result.get(5, TimeUnit.SECONDS));
            assertNull(pool.submit(TenantContextHolder::get).get(5, TimeUnit.SECONDS));
        }
        finally
        {
            pool.shutdownNow();
        }
    }
}

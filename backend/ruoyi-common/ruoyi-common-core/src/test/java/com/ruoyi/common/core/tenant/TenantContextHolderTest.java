package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
                "trace-1", null, "ADMIN_WEB");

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
}

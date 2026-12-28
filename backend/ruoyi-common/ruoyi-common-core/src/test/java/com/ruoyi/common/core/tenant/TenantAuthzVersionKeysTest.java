package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TenantAuthzVersionKeysTest
{
    @Test
    void formatsTenantAndMembershipVersionKeys()
    {
        assertEquals("hotel:tenant:1001:authz-version", TenantAuthzVersionKeys.tenantVersionKey(1001L));
        assertEquals("hotel:tenant:1001:membership:2001:authz-version",
                TenantAuthzVersionKeys.membershipVersionKey(1001L, 2001L));
    }

    @Test
    void rejectsMissingIds()
    {
        assertThrows(NullPointerException.class, () -> TenantAuthzVersionKeys.tenantVersionKey(null));
        assertThrows(NullPointerException.class,
                () -> TenantAuthzVersionKeys.membershipVersionKey(1001L, null));
    }
}

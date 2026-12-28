package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TenantTableCatalogTest
{
    @Test
    void containsTheDocumentedBusinessAndGlobalTables()
    {
        assertEquals(65, TenantTableCatalog.tenantBusinessTables().size());
        assertEquals(69, TenantTableCatalog.tenantTables().size());
        assertEquals(5, TenantTableCatalog.tenantModelTables().size());
        assertEquals(3, TenantTableCatalog.globalTables().size());
        assertTrue(TenantTableCatalog.isTenantTable("HT_BUSINESS_AUDIT_LOG"));
        assertTrue(TenantTableCatalog.isTenantTable("hotel_ops.`ht_business_audit_log`"));
        assertTrue(TenantTableCatalog.isTenantTable("ht_tenant_role"));
        assertTrue(TenantTableCatalog.isGlobalTable("ht_city"));
        assertTrue(TenantTableCatalog.isSharedTemplateTable("ht_message_template"));
        assertTrue(TenantTableCatalog.isTenantTable("ht_message_template"));
        assertFalse(TenantTableCatalog.isGlobalTable("ht_message_template"));
        assertTrue(TenantTableCatalog.tenantModelTables().contains("ht_tenant"));
        assertFalse(TenantTableCatalog.isTenantTable("ht_tenant"));
        assertFalse(TenantTableCatalog.isGlobalTable("ht_tenant"));
    }
}

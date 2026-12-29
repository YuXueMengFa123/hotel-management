package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;

import org.junit.jupiter.api.Test;

class TenantSqlGuardTest
{
    private final TenantSqlGuard guard = new TenantSqlGuard();

    @Test
    void acceptsSelectWithParameterizedTenantCondition()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE r.id = ? AND r.tenant_id = ?", 1001L);
        assertEquals(Set.of(2), result.tenantParameterIndexes());
        assertEquals(1, result.tenantTableCount());
    }

    @Test
    void acceptsReversedTenantEquality()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE ? = r.tenant_id", 1001L);
        assertEquals(Set.of(1), result.tenantParameterIndexes());
    }

    @Test
    void acceptsUnqualifiedTenantColumnForSingleTable()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "SELECT id FROM ht_tenant_role WHERE tenant_id = ?", 1001L);
        assertEquals(Set.of(1), result.tenantParameterIndexes());
    }

    @Test
    void acceptsJoinWhenEveryTenantTableHasItsOwnCondition()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "SELECT r.id FROM ht_tenant_role r JOIN ht_tenant_membership m ON m.id = r.id "
                        + "JOIN ht_city c ON c.id = ? "
                        + "WHERE r.tenant_id = ? AND m.tenant_id = ?", 1001L);
        assertEquals(Set.of(2, 3), result.tenantParameterIndexes());
        assertEquals(2, result.tenantTableCount());
    }

    @Test
    void rejectsJoinWhenOneTenantTableHasNoCondition()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT r.id FROM ht_tenant_role r JOIN ht_tenant_membership m ON m.id = r.id "
                        + "WHERE r.tenant_id = ?", 1001L));
    }

    @Test
    void rejectsOrBypass()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE r.tenant_id = ? OR r.id = ?", 1001L));
    }

    @Test
    void rejectsLiteralTenantCondition()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE r.tenant_id = 1001", 1001L));
    }

    @Test
    void rejectsMissingTenantContext()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE r.tenant_id = ?", null));
    }

    @Test
    void acceptsGlobalOnlySelectWithNullTenant()
    {
        TenantSqlGuard.GuardResult result = guard.check("SELECT id FROM ht_city WHERE id = ?", null);
        assertEquals(Set.of(), result.tenantParameterIndexes());
        assertEquals(0, result.tenantTableCount());
    }

    @Test
    void rejectsGlobalMutation()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "UPDATE ht_city SET name = ? WHERE id = ?", 1001L));
    }

    @Test
    void acceptsUpdateWithParameterizedTenantCondition()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "UPDATE ht_tenant_role r SET role_status = ? WHERE r.id = ? AND r.tenant_id = ?", 1001L);
        assertEquals(Set.of(3), result.tenantParameterIndexes());
    }

    @Test
    void rejectsUpdateWithoutTenantCondition()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "UPDATE ht_tenant_role r SET role_status = ? WHERE r.id = ?", 1001L));
    }

    @Test
    void acceptsDeleteWithParameterizedTenantCondition()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "DELETE FROM ht_tenant_role WHERE id = ? AND tenant_id = ?", 1001L);
        assertEquals(Set.of(2), result.tenantParameterIndexes());
    }

    @Test
    void rejectsDeleteWithoutTenantCondition()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "DELETE FROM ht_tenant_role WHERE id = ?", 1001L));
    }

    @Test
    void acceptsInsertWithParameterizedTenantId()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "INSERT INTO ht_tenant_role (id, tenant_id, role_code) VALUES (?, ?, ?)", 1001L);
        assertEquals(Set.of(2), result.tenantParameterIndexes());
    }

    @Test
    void rejectsInsertWithoutTenantId()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_tenant_role (id, role_code) VALUES (?, ?)", 1001L));
    }

    @Test
    void rejectsInsertWithLiteralTenantId()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_tenant_role (id, tenant_id) VALUES (?, 1001)", 1001L));
    }

    @Test
    void rejectsDuplicateTenantId()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_tenant_role (tenant_id, tenant_id) VALUES (?, ?)", 1001L));
    }

    @Test
    void rejectsNestedTenantQuery()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT r.id FROM ht_tenant_role r WHERE r.tenant_id = ? AND r.id IN "
                        + "(SELECT m.id FROM ht_tenant_membership m)", 1001L));
    }

    @Test
    void rejectsUnknownTable()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM not_a_tenant_table", 1001L));
    }

    @Test
    void rejectsModelTableHtTenant()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM ht_tenant", 1001L));
    }

    @Test
    void acceptsSharedTemplateQueryWithExplicitOrZero()
    {
        TenantSqlGuard.GuardResult result = guard.check(
                "SELECT id FROM ht_message_template WHERE (tenant_id = ? OR tenant_id = 0) AND status = ?", 1001L);
        assertEquals(Set.of(1), result.tenantParameterIndexes());
    }

    @Test
    void rejectsSharedTemplateWithoutTenantParameter()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM ht_message_template WHERE tenant_id = 0", 1001L));
    }

    @Test
    void rejectsSharedTemplateOrBypass()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM ht_message_template WHERE tenant_id = ? OR status = ?", 1001L));
    }

    @Test
    void sharedTemplateInsertStillRequiresTenantId()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_message_template (id, template_code) VALUES (?, ?)", 1001L));
    }

    @Test
    void rejectsWithQuery()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "WITH role_rows AS (SELECT id FROM ht_tenant_role WHERE tenant_id = ?) "
                        + "SELECT id FROM role_rows", 1001L));
    }

    @Test
    void rejectsMySqlExecutableCommentBypass()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT * FROM ht_merchant_user WHERE tenant_id = ? /*!50000 OR 1=1 */", 1001L));
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT * FROM ht_merchant_user WHERE tenant_id = ? /*! OR 1=1 */", 1001L));
    }

    @Test
    void rejectsAnySqlCommentMarker()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM ht_tenant_role WHERE tenant_id = ? -- bypass", 1001L));
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM ht_tenant_role WHERE tenant_id = ? # bypass", 1001L));
    }

    @Test
    void rejectsInsertOnDuplicateKeyUpdate()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_tenant_role (id, tenant_id, role_code) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE tenant_id = 99", 1001L));
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "INSERT INTO ht_tenant_role (id, tenant_id, role_code) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE role_code = VALUES(role_code)", 1001L));
    }

    @Test
    void rejectsSchemaQualifiedTenantTables()
    {
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "SELECT id FROM hotel_platform.ht_tenant_role WHERE tenant_id = ?", 1001L));
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "UPDATE hotel_platform.ht_tenant_role SET role_code = ? WHERE tenant_id = ?", 1001L));
        assertThrows(TenantIsolationException.class, () -> guard.check(
                "DELETE FROM hotel_platform.ht_tenant_role WHERE tenant_id = ?", 1001L));
    }
}

package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class TenantJdbcTemplateTest
{
    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void passesThroughValidatedSqlAndArguments()
    {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        TenantContextHolder.set(context(1001L));
        TenantJdbcTemplate template = new TenantJdbcTemplate(jdbc);

        template.update("UPDATE ht_tenant_role r SET role_status = ? WHERE r.id = ? AND r.tenant_id = ?",
                0, 9L, 1001L);

        assertEquals("UPDATE ht_tenant_role r SET role_status = ? WHERE r.id = ? AND r.tenant_id = ?", jdbc.sql);
        assertArrayEquals(new Object[] { 0, 9L, 1001L }, jdbc.args);
    }

    @Test
    void rejectsTenantArgumentThatDoesNotMatchContext()
    {
        TenantContextHolder.set(context(1001L));
        TenantJdbcTemplate template = new TenantJdbcTemplate(new RecordingJdbcTemplate());

        assertThrows(TenantIsolationException.class,
                () -> template.update("UPDATE ht_tenant_role r SET role_status = ? WHERE r.id = ? AND r.tenant_id = ?",
                        0, 9L, 1002L));
    }

    @Test
    void rejectsMissingTenantArgument()
    {
        TenantContextHolder.set(context(1001L));
        TenantJdbcTemplate template = new TenantJdbcTemplate(new RecordingJdbcTemplate());

        assertThrows(TenantIsolationException.class,
                () -> template.query("SELECT id FROM ht_tenant_role WHERE tenant_id = ?",
                        (rs, n) -> rs.getLong(1)));
    }

    @Test
    void rejectsTenantQueryWithoutTenantCondition()
    {
        TenantContextHolder.set(context(1001L));
        TenantJdbcTemplate template = new TenantJdbcTemplate(new RecordingJdbcTemplate());

        assertThrows(TenantIsolationException.class,
                () -> template.query("SELECT id FROM ht_tenant_role", (rs, n) -> rs.getLong(1)));
    }

    @Test
    void rejectsQueryWithoutTenantContext()
    {
        TenantJdbcTemplate template = new TenantJdbcTemplate(new RecordingJdbcTemplate());

        assertThrows(TenantIsolationException.class,
                () -> template.query("SELECT id FROM ht_tenant_role WHERE tenant_id = ?",
                        (rs, n) -> rs.getLong(1), 1001L));
    }

    @Test
    void executesGlobalOnlyQueryWithServiceContext()
    {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate();
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, null, null, null, "trace",
                null, "gateway", "ruoyi-gateway", Long.MAX_VALUE));
        TenantJdbcTemplate template = new TenantJdbcTemplate(jdbc);

        template.query("SELECT id FROM ht_city", (rs, n) -> rs.getLong(1));

        assertEquals("SELECT id FROM ht_city", jdbc.sql);
        assertArrayEquals(new Object[0], jdbc.args);
    }

    private static TenantContext context(Long tenantId)
    {
        return new TenantContext(PrincipalType.USER, tenantId, 2001L, 1L, "trace",
                new TenantScope("ALL_MERCHANT", Set.of(), Set.of()), "web", "ruoyi-gateway", Long.MAX_VALUE);
    }

    private static final class RecordingJdbcTemplate extends JdbcTemplate
    {
        private String sql;
        private Object[] args;

        @Override
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args)
        {
            this.sql = sql;
            this.args = args;
            return List.of();
        }

        @Override
        public int update(String sql, Object... args)
        {
            this.sql = sql;
            this.args = args;
            return 1;
        }
    }
}

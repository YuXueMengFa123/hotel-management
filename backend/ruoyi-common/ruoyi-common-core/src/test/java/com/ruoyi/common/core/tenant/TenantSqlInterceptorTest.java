package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantSqlInterceptorTest
{
    private final TenantSqlInterceptor interceptor = new TenantSqlInterceptor();
    private final Configuration configuration = new Configuration();

    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void acceptsMatchingMyBatisTenantParameter()
    {
        String sql = "SELECT id FROM ht_tenant_role WHERE id = ? AND tenant_id = ?";
        BoundSql boundSql = boundSql(sql, List.of("id", "tenantId"), Map.of("id", 10L, "tenantId", 1001L));
        runAs(1001L, () -> assertDoesNotThrow(() -> interceptor.validate(
                sql, boundSql, configuration, boundSql.getParameterObject(), "test.select")));
    }

    @Test
    void rejectsMismatchedMyBatisTenantParameter()
    {
        String sql = "SELECT id FROM ht_tenant_role WHERE id = ? AND tenant_id = ?";
        BoundSql boundSql = boundSql(sql, List.of("id", "tenantId"), Map.of("id", 10L, "tenantId", 2002L));
        runAs(1001L, () -> assertThrows(TenantIsolationException.class, () -> interceptor.validate(
                sql, boundSql, configuration, boundSql.getParameterObject(), "test.select")));
    }

    @Test
    void rejectsMyBatisQueryWithoutTenantCondition()
    {
        String sql = "SELECT id FROM ht_tenant_role WHERE id = ?";
        BoundSql boundSql = boundSql(sql, List.of("id"), Map.of("id", 10L));
        runAs(1001L, () -> assertThrows(TenantIsolationException.class, () -> interceptor.validate(
                sql, boundSql, configuration, boundSql.getParameterObject(), "test.select")));
    }

    @Test
    void acceptsSharedTemplateWithMyBatisParameter()
    {
        String sql = "SELECT id FROM ht_message_template WHERE (tenant_id = ? OR tenant_id = 0) AND status = ?";
        BoundSql boundSql = boundSql(sql, List.of("tenantId", "status"), Map.of("tenantId", 1001L, "status", 1));
        runAs(1001L, () -> assertDoesNotThrow(() -> interceptor.validate(
                sql, boundSql, configuration, boundSql.getParameterObject(), "test.select")));
    }

    @Test
    void skipsStatementsWithoutHotelTablesAndWithoutTenantContext()
    {
        String sql = "SELECT id FROM sys_user WHERE user_name = ?";
        BoundSql boundSql = boundSql(sql, List.of("userName"), Map.of("userName", "admin"));
        assertDoesNotThrow(() -> interceptor.validate(
                sql, boundSql, configuration, boundSql.getParameterObject(), "test.sys"));
    }

    private BoundSql boundSql(String sql, List<String> properties, Object parameter)
    {
        List<ParameterMapping> mappings = properties.stream()
                .map(property -> new ParameterMapping.Builder(configuration, property, Object.class).build())
                .toList();
        return new BoundSql(configuration, sql, mappings, parameter);
    }

    private void runAs(Long tenantId, Runnable action)
    {
        TenantContext context = new TenantContext(PrincipalType.USER, tenantId, 1L, 1L, "trace-1",
                new TenantScope("TENANT", java.util.Set.of(), java.util.Set.of()), "gateway", "auth", 4102444800L);
        TenantContextHolder.runWith(context, action);
    }
}

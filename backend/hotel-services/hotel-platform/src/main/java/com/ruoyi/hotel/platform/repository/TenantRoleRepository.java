package com.ruoyi.hotel.platform.repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.common.core.tenant.TenantJdbcTemplate;
import com.ruoyi.hotel.platform.service.TenantRoleView;

/**
 * 当前租户角色的只读查询。查询全部经过 common-core 的 TenantJdbcTemplate，
 * SQL 必须显式携带参数化 tenant_id 条件，由 TenantSqlGuard 校验。
 */
@Repository
public class TenantRoleRepository
{
    private static final String ROLE_SQL = """
            SELECT r.id, r.tenant_id, r.role_code, r.role_name, r.data_scope_type, r.role_status
            FROM ht_tenant_role r
            WHERE r.id = ? AND r.tenant_id = ?
            """;

    private static final String PERMISSION_SQL = """
            SELECT p.permission_code
            FROM ht_tenant_role_permission p
            WHERE p.role_id = ? AND p.tenant_id = ?
            """;

    private final TenantJdbcTemplate tenantJdbcTemplate;

    public TenantRoleRepository(JdbcTemplate jdbcTemplate)
    {
        this.tenantJdbcTemplate = new TenantJdbcTemplate(jdbcTemplate);
    }

    public TenantRoleView findById(Long roleId)
    {
        TenantContext context = TenantContextHolder.require();
        Long tenantId = context.tenantId();
        List<TenantRoleView> rows = tenantJdbcTemplate.query(ROLE_SQL, (rs, rowNum) -> new TenantRoleView(
                rs.getLong("id"), rs.getLong("tenant_id"), rs.getString("role_code"),
                rs.getString("role_name"), rs.getString("data_scope_type"), rs.getInt("role_status") == 1,
                List.of()), roleId, tenantId);
        if (rows.isEmpty())
        {
            return null;
        }
        TenantRoleView row = rows.get(0);
        List<String> permissions = new ArrayList<>(tenantJdbcTemplate.query(PERMISSION_SQL,
                (rs, rowNum) -> rs.getString("permission_code"), roleId, tenantId));
        permissions.sort(Comparator.naturalOrder());
        return new TenantRoleView(row.id(), row.tenantId(), row.roleCode(), row.roleName(), row.dataScopeType(),
                row.enabled(), List.copyOf(permissions));
    }
}

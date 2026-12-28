package com.ruoyi.hotel.platform.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.ruoyi.system.api.model.TenantMembership;

/**
 * 平台成员关系仓储，按 DB V1.3 的 ht_tenant* 表读取有效数据并执行受控状态变更。
 */
@Repository
public class PlatformMembershipRepository
{
    private static final String TENANT_STATUS_SQL = """
            UPDATE ht_tenant
            SET tenant_status = ?
            WHERE id = ?
            """;

    private static final String MEMBERSHIP_STATUS_SQL = """
            UPDATE ht_tenant_membership
            SET membership_status = ?
            WHERE id = ? AND tenant_id = ?
            """;

    private static final String REVOKE_MEMBERSHIP_ROLE_SQL = """
            DELETE FROM ht_tenant_membership_role
            WHERE membership_id = ? AND role_id = ? AND tenant_id = ?
            """;

    private static final String MEMBERSHIP_SQL = """
            SELECT m.id, m.tenant_id, t.tenant_no, t.tenant_name, t.tenant_type, t.tenant_status,
                   m.membership_status, m.is_owner, t.expire_time
            FROM ht_tenant_membership m
            JOIN ht_tenant t ON t.id = m.tenant_id
            WHERE m.sys_user_id = ?
            ORDER BY m.id
            """;

    private static final String ROLE_SQL = """
            SELECT r.role_code, r.data_scope_type
            FROM ht_tenant_membership_role mr
            JOIN ht_tenant_role r ON r.id = mr.role_id AND r.tenant_id = mr.tenant_id
            WHERE mr.membership_id = ? AND mr.tenant_id = ? AND r.role_status = 1
            ORDER BY r.id
            """;

    private static final String PERMISSION_SQL = """
            SELECT DISTINCT p.permission_code
            FROM ht_tenant_membership_role mr
            JOIN ht_tenant_role r ON r.id = mr.role_id AND r.tenant_id = mr.tenant_id
            JOIN ht_tenant_role_permission p ON p.role_id = r.id AND p.tenant_id = r.tenant_id
            WHERE mr.membership_id = ? AND mr.tenant_id = ? AND r.role_status = 1
            ORDER BY p.permission_code
            """;

    private final JdbcTemplate jdbcTemplate;

    public PlatformMembershipRepository(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<TenantMembership> findByUserId(Long userId)
    {
        List<TenantMembership> memberships = jdbcTemplate.query(MEMBERSHIP_SQL, this::mapMembership, userId);
        for (TenantMembership membership : memberships)
        {
            fillRolesAndPermissions(membership);
        }
        return memberships;
    }

    public int updateTenantStatus(Long tenantId, String status)
    {
        return jdbcTemplate.update(TENANT_STATUS_SQL, status, tenantId);
    }

    public int updateMembershipStatus(Long tenantId, Long membershipId, String status)
    {
        return jdbcTemplate.update(MEMBERSHIP_STATUS_SQL, status, membershipId, tenantId);
    }

    public int revokeMembershipRole(Long tenantId, Long membershipId, Long roleId)
    {
        return jdbcTemplate.update(REVOKE_MEMBERSHIP_ROLE_SQL, membershipId, roleId, tenantId);
    }

    private void fillRolesAndPermissions(TenantMembership membership)
    {
        Set<String> roles = new LinkedHashSet<>();
        Set<String> scopeTypes = new HashSet<>();
        jdbcTemplate.query(ROLE_SQL, rs -> {
            roles.add(rs.getString("role_code"));
            scopeTypes.add(rs.getString("data_scope_type"));
        }, membership.getMembershipId(), membership.getTenantId());
        membership.setRoles(roles);
        membership.setPermissions(new LinkedHashSet<>(
                jdbcTemplate.queryForList(PERMISSION_SQL, String.class, membership.getMembershipId(),
                        membership.getTenantId())));
        membership.setDataScopeType(broadestScope(scopeTypes));
        membership.setMerchantIds(new LinkedHashSet<>());
        membership.setStoreIds(new LinkedHashSet<>());
    }

    private TenantMembership mapMembership(ResultSet rs, int rowNum) throws SQLException
    {
        TenantMembership membership = new TenantMembership();
        membership.setMembershipId(rs.getLong("id"));
        membership.setTenantId(rs.getLong("tenant_id"));
        membership.setTenantNo(rs.getString("tenant_no"));
        membership.setTenantName(rs.getString("tenant_name"));
        membership.setTenantType(rs.getString("tenant_type"));
        membership.setTenantStatus(rs.getString("tenant_status"));
        membership.setMembershipStatus(rs.getString("membership_status"));
        membership.setOwner(rs.getBoolean("is_owner"));
        Date expireTime = rs.getTimestamp("expire_time");
        membership.setExpireTime(expireTime);
        return membership;
    }

    /**
     * V1.3 未提供商户/门店范围映射表，S3-03 只确定范围类型；具体 ID 由后续授权任务补齐。
     */
    private static String broadestScope(Set<String> scopeTypes)
    {
        if (scopeTypes.contains("ALL_MERCHANT"))
        {
            return "ALL_MERCHANT";
        }
        if (scopeTypes.contains("ASSIGNED_MERCHANT"))
        {
            return "ASSIGNED_MERCHANT";
        }
        if (scopeTypes.contains("ASSIGNED_STORE"))
        {
            return "ASSIGNED_STORE";
        }
        return null;
    }
}

package com.ruoyi.common.core.tenant;

import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/**
 * 租户 JDBC 数据访问入口：SQL 先经 TenantSqlGuard 校验已有 tenant_id 条件，
 * 再校验调用参数与当前 TenantContext 的租户标识一致。本类只校验、不改写 SQL。
 * PlatformMembershipRepository / PlatformOutboxRepository 的平台内部受控例外
 * 直接使用 Spring JdbcTemplate，不经过本入口。
 */
public class TenantJdbcTemplate
{
    private static final Logger log = LoggerFactory.getLogger(TenantJdbcTemplate.class);

    private final JdbcTemplate jdbcTemplate;
    private final TenantSqlGuard guard = new TenantSqlGuard();

    public TenantJdbcTemplate(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args)
    {
        Object[] parameters = validate(sql, args);
        return jdbcTemplate.query(sql, rowMapper, parameters);
    }

    public int update(String sql, Object... args)
    {
        Object[] parameters = validate(sql, args);
        return jdbcTemplate.update(sql, parameters);
    }

    private Object[] validate(String sql, Object[] args)
    {
        TenantContext context = TenantContextHolder.get();
        if (context == null)
        {
            log.warn("租户数据访问被拒绝: 缺少租户上下文");
            throw new TenantIsolationException("缺少租户上下文");
        }
        TenantSqlGuard.GuardResult result = guard.check(sql, context.tenantId());
        Object[] parameters = args == null ? new Object[0] : args;
        for (Integer index : result.tenantParameterIndexes())
        {
            if (index == null || index < 1 || index > parameters.length)
            {
                log.warn("租户数据访问被拒绝: 租户参数索引越界 index={}", index);
                throw new TenantIsolationException("租户 SQL 参数索引越界");
            }
            if (!Objects.equals(context.tenantId(), parameters[index - 1]))
            {
                log.warn("租户数据访问被拒绝: 租户参数与上下文不一致 index={}", index);
                throw new TenantIsolationException("租户 SQL 参数与当前租户上下文不一致");
            }
        }
        return parameters;
    }
}

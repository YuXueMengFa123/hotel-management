package com.ruoyi.common.core.tenant;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 酒店业务 Mapper 的租户 SQL 守卫。复用 {@link TenantSqlGuard} 校验租户表
 * 必须带参数化 tenant_id，并通过 MyBatis 参数映射核对参数值与当前上下文一致。
 * 仅拦截实际涉及酒店表的语句；非酒店表（系统管理表）不进入租户规则。
 */
@Intercepts({
        @Signature(type = Executor.class, method = "query", args = {
                MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class }),
        @Signature(type = Executor.class, method = "query", args = {
                MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class,
                CacheKey.class, BoundSql.class }),
        @Signature(type = Executor.class, method = "queryCursor", args = {
                MappedStatement.class, Object.class, RowBounds.class }),
        @Signature(type = Executor.class, method = "update", args = { MappedStatement.class, Object.class })
})
public class TenantSqlInterceptor implements Interceptor
{
    private static final Logger log = LoggerFactory.getLogger(TenantSqlInterceptor.class);

    private static final Pattern HOTEL_TABLE = Pattern.compile("(?i)(?<![a-z0-9_])(?:"
            + hotelTableNames() + ")(?![a-z0-9_])");

    private final TenantSqlGuard guard = new TenantSqlGuard();

    @Override
    public Object intercept(Invocation invocation) throws Throwable
    {
        Object[] args = invocation.getArgs();
        MappedStatement statement = (MappedStatement) args[0];
        Object parameter = args.length > 1 ? args[1] : null;
        BoundSql boundSql = statement.getBoundSql(parameter);
        validate(boundSql.getSql(), boundSql, statement.getConfiguration(), parameter, statement.getId());
        return invocation.proceed();
    }

    @Override
    public Object plugin(Object target)
    {
        return Plugin.wrap(target, this);
    }

    /**
     * 对一条已经生成的 MyBatis SQL 执行租户校验。包内可见以便直接测试参数映射。
     */
    void validate(String sql, BoundSql boundSql, Configuration configuration, Object parameter, String statementId)
    {
        String normalized = normalizeSql(sql);
        if (!HOTEL_TABLE.matcher(normalized).find())
        {
            return;
        }
        TenantContext context = TenantContextHolder.get();
        Long tenantId = context == null ? null : context.tenantId();
        TenantSqlGuard.GuardResult result = guard.check(sql, tenantId);
        List<ParameterMapping> mappings = boundSql.getParameterMappings();
        for (Integer index : result.tenantParameterIndexes())
        {
            if (index == null || index < 1 || index > mappings.size())
            {
                log.warn("MyBatis 租户 SQL 被拒绝 statement={} 参数索引越界 index={}", statementId, index);
                throw new TenantIsolationException("租户 SQL 参数索引越界");
            }
            String property = mappings.get(index - 1).getProperty();
            Object value = resolveValue(boundSql, configuration, parameter, property);
            if (!sameTenant(value, tenantId))
            {
                log.warn("MyBatis 租户 SQL 被拒绝 statement={} 租户参数与上下文不一致 index={}",
                        statementId, index);
                throw new TenantIsolationException("租户 SQL 参数与当前租户上下文不一致");
            }
        }
        log.debug("MyBatis 租户 SQL 校验通过: statement={}, tenantTableCount={}, tenantParameters={}",
                statementId, result.tenantTableCount(), result.tenantParameterIndexes());
    }

    private Object resolveValue(BoundSql boundSql, Configuration configuration, Object parameter, String property)
    {
        if (property == null || property.isBlank())
        {
            throw new TenantIsolationException("无法校验租户参数");
        }
        if (boundSql.hasAdditionalParameter(property))
        {
            return boundSql.getAdditionalParameter(property);
        }
        if (parameter == null)
        {
            throw new TenantIsolationException("缺少租户参数值");
        }
        if (configuration.getTypeHandlerRegistry().hasTypeHandler(parameter.getClass()))
        {
            if (boundSql.getParameterMappings().size() == 1)
            {
                return parameter;
            }
            throw new TenantIsolationException("无法校验多参数语句的租户参数");
        }
        try
        {
            MetaObject metaObject = configuration.newMetaObject(parameter);
            return metaObject.getValue(property);
        }
        catch (RuntimeException ex)
        {
            throw new TenantIsolationException("无法读取租户参数值: " + property, ex);
        }
    }

    private boolean sameTenant(Object value, Long tenantId)
    {
        if (value instanceof Number number && tenantId != null)
        {
            return number.longValue() == tenantId;
        }
        return Objects.equals(value, tenantId);
    }

    private String normalizeSql(String sql)
    {
        return sql == null ? "" : sql.replace("`", "").replace("\"", "").toLowerCase(Locale.ROOT);
    }

    private static String hotelTableNames()
    {
        java.util.Set<String> names = new java.util.TreeSet<>();
        names.addAll(TenantTableCatalog.tenantTables());
        names.addAll(TenantTableCatalog.globalTables());
        names.addAll(TenantTableCatalog.tenantModelTables());
        return String.join("|", names.stream().map(Pattern::quote).toList());
    }
}

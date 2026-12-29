package com.ruoyi.common.core.tenant;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.Parenthesis;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.update.Update;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 租户 SQL 守卫。只校验、不改写 SQL：租户表白名单内的每个表都必须已有
 * 参数化的 tenant_id 条件，INSERT 必须显式写入参数化的 tenant_id。
 * 条件缺失、OR 绕过、字面量租户、嵌套查询、未知表和无租户上下文默认拒绝。
 */
public final class TenantSqlGuard
{
    private static final Logger log = LoggerFactory.getLogger(TenantSqlGuard.class);

    public GuardResult check(String sql, Long tenantId)
    {
        if (sql == null || sql.isBlank())
        {
            throw rejected("租户 SQL 为空");
        }
        // MySQL 会执行 /*! ... */ 内的条件，JSqlParser 4.7 却可能把这类块注释忽略。
        // 拒绝所有注释标记（/*、*/、--、#），避免解析器/数据库语义差异造成绕过。
        if (sql.contains("/*") || sql.contains("*/") || sql.contains("--") || sql.contains("#"))
        {
            throw rejected("租户 SQL 不允许包含注释");
        }
        final Statement statement;
        try
        {
            statement = CCJSqlParserUtil.parse(sql);
        }
        catch (JSQLParserException ex)
        {
            throw rejected("租户 SQL 无法解析");
        }
        try
        {
            GuardResult result;
            if (statement instanceof PlainSelect select)
            {
                result = checkSelect(statement, select, tenantId);
            }
            else if (statement instanceof Update update)
            {
                result = checkUpdate(statement, update, tenantId);
            }
            else if (statement instanceof Delete delete)
            {
                result = checkDelete(statement, delete, tenantId);
            }
            else if (statement instanceof Insert insert)
            {
                result = checkInsert(statement, insert, tenantId);
            }
            else
            {
                throw new TenantIsolationException("不支持的租户 SQL 类型");
            }
            log.debug("租户 SQL 校验通过: tenantTableCount={}, tenantParameters={}",
                    result.tenantTableCount(), result.tenantParameterIndexes());
            return result;
        }
        catch (TenantIsolationException ex)
        {
            log.warn("租户 SQL 拦截: {}", ex.getMessage());
            throw ex;
        }
        catch (RuntimeException ex)
        {
            log.warn("租户 SQL 拦截: 校验异常");
            throw new TenantIsolationException("租户 SQL 校验失败", ex);
        }
    }

    private GuardResult checkSelect(Statement statement, PlainSelect select, Long tenantId)
    {
        if (select.getWithItemsList() != null && !select.getWithItemsList().isEmpty())
        {
            throw new TenantIsolationException("不支持 WITH 查询");
        }
        List<Table> tables = topLevelTables(select);
        rejectNestedTables(statement, tables.size());
        requireTenantContextIfNeeded(tables, tenantId);
        Set<Integer> parameters = new HashSet<>();
        for (Table table : tables)
        {
            if (!TenantTableCatalog.isTenantTable(table.getName()))
            {
                continue;
            }
            Integer index = findTenantParameter(select.getWhere(), table, tables.size());
            if (index == null)
            {
                throw new TenantIsolationException("租户表缺少参数化 tenant_id 条件: " + table.getName());
            }
            parameters.add(index);
        }
        return new GuardResult(Set.copyOf(parameters), tenantTableCount(tables));
    }

    private GuardResult checkUpdate(Statement statement, Update update, Long tenantId)
    {
        if (update.getFromItem() != null || (update.getJoins() != null && !update.getJoins().isEmpty())
                || (update.getStartJoins() != null && !update.getStartJoins().isEmpty())
                || update.getSelect() != null)
        {
            throw new TenantIsolationException("不支持带 JOIN/FROM/子查询的 UPDATE");
        }
        Table table = update.getTable();
        validateTable(table);
        if (!TenantTableCatalog.isTenantTable(table.getName()))
        {
            throw new TenantIsolationException("全局表不允许通过租户守卫更新: " + table.getName());
        }
        requireTenantContextIfNeeded(List.of(table), tenantId);
        rejectNestedTables(statement, 1);
        Integer index = findTenantParameter(update.getWhere(), table, 1);
        if (index == null)
        {
            throw new TenantIsolationException("租户表缺少参数化 tenant_id 条件: " + table.getName());
        }
        return new GuardResult(Set.of(index), 1);
    }

    private GuardResult checkDelete(Statement statement, Delete delete, Long tenantId)
    {
        if ((delete.getUsingList() != null && !delete.getUsingList().isEmpty())
                || (delete.getJoins() != null && !delete.getJoins().isEmpty())
                || (delete.getTables() != null && delete.getTables().size() > 1))
        {
            throw new TenantIsolationException("不支持带 JOIN/USING 的 DELETE");
        }
        Table table = delete.getTable();
        validateTable(table);
        if (!TenantTableCatalog.isTenantTable(table.getName()))
        {
            throw new TenantIsolationException("全局表不允许通过租户守卫删除: " + table.getName());
        }
        requireTenantContextIfNeeded(List.of(table), tenantId);
        rejectNestedTables(statement, 1);
        Integer index = findTenantParameter(delete.getWhere(), table, 1);
        if (index == null)
        {
            throw new TenantIsolationException("租户表缺少参数化 tenant_id 条件: " + table.getName());
        }
        return new GuardResult(Set.of(index), 1);
    }

    private GuardResult checkInsert(Statement statement, Insert insert, Long tenantId)
    {
        if ((insert.getDuplicateUpdateSets() != null && !insert.getDuplicateUpdateSets().isEmpty())
                || insert.isUseDuplicate())
        {
            throw new TenantIsolationException("不支持 INSERT ... ON DUPLICATE KEY UPDATE");
        }
        Table table = insert.getTable();
        validateTable(table);
        if (!TenantTableCatalog.isTenantTable(table.getName()))
        {
            throw new TenantIsolationException("全局表不允许通过租户守卫写入: " + table.getName());
        }
        requireTenantContextIfNeeded(List.of(table), tenantId);
        if (insert.getValues() == null || insert.getColumns() == null || insert.getColumns().isEmpty())
        {
            throw new TenantIsolationException("仅支持带列清单的单行 VALUES INSERT");
        }
        ExpressionList<?> values = insert.getValues().getExpressions();
        if (values == null || values.size() != insert.getColumns().size())
        {
            throw new TenantIsolationException("仅支持带列清单的单行 VALUES INSERT");
        }
        int tenantColumn = -1;
        for (int i = 0; i < insert.getColumns().size(); i++)
        {
            Column column = insert.getColumns().get(i);
            if ("tenant_id".equalsIgnoreCase(column.getColumnName()))
            {
                if (tenantColumn >= 0)
                {
                    throw new TenantIsolationException("INSERT 不得重复写入 tenant_id");
                }
                tenantColumn = i;
            }
        }
        if (tenantColumn < 0)
        {
            throw new TenantIsolationException("INSERT 必须显式写入 tenant_id");
        }
        if (!(values.get(tenantColumn) instanceof JdbcParameter parameter))
        {
            throw new TenantIsolationException("INSERT 的 tenant_id 必须为参数");
        }
        rejectNestedTables(statement, 1);
        return new GuardResult(Set.of(parameterIndex(parameter)), 1);
    }

    private List<Table> topLevelTables(PlainSelect select)
    {
        if (select.getFromItem() == null)
        {
            return List.of();
        }
        if (!(select.getFromItem() instanceof Table from))
        {
            throw new TenantIsolationException("不支持派生表或表函数作为 FROM");
        }
        List<Table> tables = new ArrayList<>();
        tables.add(from);
        if (select.getJoins() != null)
        {
            for (Join join : select.getJoins())
            {
                if (!(join.getRightItem() instanceof Table table))
                {
                    throw new TenantIsolationException("不支持 JOIN 派生表或表函数");
                }
                tables.add(table);
            }
        }
        for (Table table : tables)
        {
            validateTable(table);
        }
        return tables;
    }

    private void validateTable(Table table)
    {
        if (table == null || table.getName() == null || table.getName().isBlank())
        {
            throw new TenantIsolationException("缺少目标表");
        }
        if ((table.getSchemaName() != null && !table.getSchemaName().isBlank())
                || (table.getDatabase() != null && table.getDatabase().getDatabaseName() != null
                        && !table.getDatabase().getDatabaseName().isBlank())
                || table.getName().contains("."))
        {
            throw new TenantIsolationException("不允许 schema/database 限定的租户表: " + table.getName());
        }
        if (!TenantTableCatalog.isTenantTable(table.getName()) && !TenantTableCatalog.isGlobalTable(table.getName()))
        {
            throw new TenantIsolationException("表不在租户/全局白名单: " + table.getName());
        }
    }

    private void requireTenantContextIfNeeded(List<Table> tables, Long tenantId)
    {
        if (tenantId != null)
        {
            return;
        }
        for (Table table : tables)
        {
            if (TenantTableCatalog.isTenantTable(table.getName()))
            {
                throw new TenantIsolationException("缺少租户上下文");
            }
        }
    }

    private void rejectNestedTables(Statement statement, int topLevelCount)
    {
        List<String> all = new TablesNamesFinder().getTableList(statement);
        if (all.size() != topLevelCount)
        {
            throw new TenantIsolationException("不支持嵌套查询或 WITH 内的租户表");
        }
    }

    private int tenantTableCount(List<Table> tables)
    {
        int count = 0;
        for (Table table : tables)
        {
            if (TenantTableCatalog.isTenantTable(table.getName()))
            {
                count++;
            }
        }
        return count;
    }

    private Integer findTenantParameter(Expression where, Table table, int tableCount)
    {
        List<Expression> parts = new ArrayList<>();
        collectConjuncts(where, parts);
        for (Expression part : parts)
        {
            Integer index = tenantParameterEquality(part, table, tableCount);
            if (index != null)
            {
                return index;
            }
            if (TenantTableCatalog.isSharedTemplateTable(table.getName()))
            {
                index = sharedTemplateParameter(part, table, tableCount);
                if (index != null)
                {
                    return index;
                }
            }
        }
        return null;
    }

    private Integer tenantParameterEquality(Expression expression, Table table, int tableCount)
    {
        Expression current = unwrap(expression);
        if (!(current instanceof EqualsTo equals))
        {
            return null;
        }
        if (equals.getLeftExpression() instanceof JdbcParameter parameter
                && isTenantColumn(equals.getRightExpression(), table, tableCount))
        {
            return parameterIndex(parameter);
        }
        if (equals.getRightExpression() instanceof JdbcParameter parameter
                && isTenantColumn(equals.getLeftExpression(), table, tableCount))
        {
            return parameterIndex(parameter);
        }
        return null;
    }

    private Integer sharedTemplateParameter(Expression expression, Table table, int tableCount)
    {
        Expression current = unwrap(expression);
        if (!(current instanceof OrExpression or))
        {
            return null;
        }
        Integer left = tenantParameterEquality(or.getLeftExpression(), table, tableCount);
        if (left != null && isTenantZero(or.getRightExpression(), table, tableCount))
        {
            return left;
        }
        Integer right = tenantParameterEquality(or.getRightExpression(), table, tableCount);
        if (right != null && isTenantZero(or.getLeftExpression(), table, tableCount))
        {
            return right;
        }
        return null;
    }

    private boolean isTenantZero(Expression expression, Table table, int tableCount)
    {
        Expression current = unwrap(expression);
        if (!(current instanceof EqualsTo equals))
        {
            return false;
        }
        return (isTenantColumn(equals.getLeftExpression(), table, tableCount)
                && isZero(equals.getRightExpression()))
                || (isTenantColumn(equals.getRightExpression(), table, tableCount)
                        && isZero(equals.getLeftExpression()));
    }

    private boolean isZero(Expression expression)
    {
        Expression current = unwrap(expression);
        return current instanceof LongValue value && value.getValue() == 0L;
    }

    private boolean isTenantColumn(Expression expression, Table table, int tableCount)
    {
        if (!(expression instanceof Column column) || !"tenant_id".equalsIgnoreCase(column.getColumnName()))
        {
            return false;
        }
        Table qualifier = column.getTable();
        if (qualifier == null || qualifier.getName() == null || qualifier.getName().isBlank())
        {
            return tableCount == 1;
        }
        String name = normalize(qualifier.getName());
        String tableName = normalize(table.getName());
        String alias = table.getAlias() == null ? null : normalize(table.getAlias().getName());
        return name.equals(tableName) || name.equals(alias);
    }

    private int parameterIndex(JdbcParameter parameter)
    {
        if (parameter.isUseFixedIndex())
        {
            throw new TenantIsolationException("不支持固定索引的租户参数");
        }
        Integer index = parameter.getIndex();
        if (index == null || index <= 0)
        {
            throw new TenantIsolationException("租户 SQL 参数索引无效");
        }
        return index;
    }

    private void collectConjuncts(Expression expression, List<Expression> parts)
    {
        if (expression == null)
        {
            return;
        }
        Expression current = unwrap(expression);
        if (current instanceof AndExpression and)
        {
            collectConjuncts(and.getLeftExpression(), parts);
            collectConjuncts(and.getRightExpression(), parts);
        }
        else
        {
            parts.add(current);
        }
    }

    private Expression unwrap(Expression expression)
    {
        Expression current = expression;
        while (current instanceof Parenthesis parenthesis)
        {
            current = parenthesis.getExpression();
        }
        return current;
    }

    private String normalize(String value)
    {
        return value == null ? "" : value.trim().replace("`", "").replace("\"", "")
                .toLowerCase(Locale.ROOT);
    }

    private TenantIsolationException rejected(String message)
    {
        log.warn("租户 SQL 拦截: {}", message);
        return new TenantIsolationException(message);
    }

    public record GuardResult(Set<Integer> tenantParameterIndexes, int tenantTableCount)
    {
    }
}

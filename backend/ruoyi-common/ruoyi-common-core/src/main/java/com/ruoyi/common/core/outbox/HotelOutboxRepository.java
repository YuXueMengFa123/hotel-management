package com.ruoyi.common.core.outbox;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 公共本地 Outbox 仓储。每个服务只在自己的 Schema 上使用该组件，不跨服务写库。
 * 表结构沿用 DB V1.3，不增加事件版本/发生时间列；这些字段放在 payload JSON 中。
 */
public class HotelOutboxRepository
{
    private static final String COLUMNS = """
            id, tenant_id, trace_id, event_id, aggregate_type, aggregate_id, event_type,
            payload, retry_count
            """;

    private static final String INSERT_SQL = """
            INSERT INTO ht_event_outbox
                (id, tenant_id, merchant_id, store_id, operator_id, trace_id, event_id,
                 aggregate_type, aggregate_id, event_type, payload, publish_status, retry_count, create_time)
            VALUES (?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)
            """;

    private static final String PENDING_PREDICATE =
            " publish_status = 'PENDING' AND (next_retry_time IS NULL OR next_retry_time <= ?) ";

    private static final String PENDING_SQL = "SELECT " + COLUMNS + " FROM ht_event_outbox WHERE " + PENDING_PREDICATE
            + " ORDER BY create_time, id LIMIT ?";

    private static final String CLAIM_SELECT_PREFIX = "SELECT " + COLUMNS + " FROM ht_event_outbox WHERE " + PENDING_PREDICATE
            + " ORDER BY create_time, id LIMIT ?";

    private static final String CLAIM_LEASE_SQL = """
            UPDATE ht_event_outbox
            SET next_retry_time = ?
            WHERE id = ? AND publish_status = 'PENDING'
              AND (next_retry_time IS NULL OR next_retry_time <= ?)
            """;

    private static final String MARK_SUCCESS_SQL = """
            UPDATE ht_event_outbox
            SET publish_status = 'SUCCESS', publish_time = ?, next_retry_time = NULL
            WHERE id = ? AND publish_status = 'PENDING'
            """;

    private static final String MARK_SUCCESS_BY_LEASE_SQL = """
            UPDATE ht_event_outbox
            SET publish_status = 'SUCCESS', publish_time = ?, next_retry_time = NULL
            WHERE id = ? AND publish_status = 'PENDING' AND next_retry_time = ?
            """;

    private static final String MARK_RETRY_SQL = """
            UPDATE ht_event_outbox
            SET retry_count = ?, next_retry_time = ?
            WHERE id = ? AND publish_status = 'PENDING'
            """;

    private static final String MARK_RETRY_BY_LEASE_SQL = """
            UPDATE ht_event_outbox
            SET retry_count = ?, next_retry_time = ?
            WHERE id = ? AND publish_status = 'PENDING' AND next_retry_time = ?
            """;

    private static final String MARK_FAILED_BY_LEASE_SQL = """
            UPDATE ht_event_outbox
            SET publish_status = 'FAILED', retry_count = ?, next_retry_time = NULL, publish_time = NULL
            WHERE id = ? AND publish_status = 'PENDING' AND next_retry_time = ?
            """;

    private static final String FAILED_SQL = "SELECT " + COLUMNS + " FROM ht_event_outbox WHERE publish_status = 'FAILED'"
            + " ORDER BY create_time, id LIMIT ?";

    private static final String REPLAY_FAILED_SQL = """
            UPDATE ht_event_outbox
            SET publish_status = 'PENDING', retry_count = 0, next_retry_time = ?
            WHERE id = ? AND publish_status = 'FAILED'
            """;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final boolean h2;

    public HotelOutboxRepository(JdbcTemplate jdbcTemplate)
    {
        this(jdbcTemplate, null);
    }

    public HotelOutboxRepository(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager)
    {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionManager == null ? null : new TransactionTemplate(transactionManager);
        this.h2 = detectH2(jdbcTemplate);
    }

    private static boolean detectH2(JdbcTemplate jdbc)
    {
        if (jdbc == null)
        {
            return false;
        }
        try
        {
            Boolean result = jdbc.execute((ConnectionCallback<Boolean>) connection -> connection.getMetaData()
                    .getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2"));
            return Boolean.TRUE.equals(result);
        }
        catch (Exception ignored)
        {
            return false;
        }
    }

    public void insert(long id, Long tenantId, Long operatorId, String traceId, String eventId,
            String aggregateType, String aggregateId, String eventType, String payload, Instant createdAt)
    {
        jdbcTemplate.update(INSERT_SQL, id, tenantId, operatorId, traceId, eventId, aggregateType,
                aggregateId, eventType, payload, timestamp(createdAt));
    }

    public List<HotelOutboxEvent> findPending(int limit, Instant now)
    {
        return jdbcTemplate.query(PENDING_SQL, this::mapRow, timestamp(now), limit);
    }

    /**
     * 原子认领一批到期事件：在同一事务中锁定候选行并把 next_retry_time 设为认领租约到期时间。
     * 其它实例不会在同一租约窗口内再次认领这些行；租约到期后行会重新变为可认领。
     */
    public List<HotelOutboxEvent> claimPending(int limit, Instant now, Instant leaseUntil)
    {
        if (transactionTemplate == null)
        {
            throw new IllegalStateException("认领 Outbox 事件需要事务管理器");
        }
        return transactionTemplate.execute(status ->
        {
            String lockClause = h2 ? " FOR UPDATE" : " FOR UPDATE SKIP LOCKED";
            List<HotelOutboxEvent> rows = jdbcTemplate.query(CLAIM_SELECT_PREFIX + lockClause, this::mapRow,
                    timestamp(now), limit);
            for (HotelOutboxEvent row : rows)
            {
                jdbcTemplate.update(CLAIM_LEASE_SQL, timestamp(leaseUntil), row.id(), timestamp(now));
            }
            return rows;
        });
    }

    public int markPublished(long id, Instant publishedAt)
    {
        return jdbcTemplate.update(MARK_SUCCESS_SQL, timestamp(publishedAt), id);
    }

    public int markPublished(long id, Instant publishedAt, Instant leaseUntil)
    {
        return jdbcTemplate.update(MARK_SUCCESS_BY_LEASE_SQL, timestamp(publishedAt), id,
                timestamp(leaseUntil));
    }

    public int markRetry(long id, int retryCount, Instant nextRetryTime)
    {
        return jdbcTemplate.update(MARK_RETRY_SQL, retryCount, timestamp(nextRetryTime), id);
    }

    public int markRetry(long id, int retryCount, Instant nextRetryTime, Instant leaseUntil)
    {
        return jdbcTemplate.update(MARK_RETRY_BY_LEASE_SQL, retryCount, timestamp(nextRetryTime), id,
                timestamp(leaseUntil));
    }

    /**
     * 将已达最大发布尝试次数的事件标记为 FAILED，等待运维查询并人工重放。
     */
    public int markFailed(long id, int retryCount, Instant leaseUntil)
    {
        return jdbcTemplate.update(MARK_FAILED_BY_LEASE_SQL, retryCount, id, timestamp(leaseUntil));
    }

    public List<HotelOutboxEvent> findFailed(int limit)
    {
        return jdbcTemplate.query(FAILED_SQL, this::mapRow, limit);
    }

    /**
     * 人工重放：把 FAILED 事件重置为 PENDING，并重置重试次数与下一轮可认领时间。
     */
    public int replayFailed(long id, Instant now)
    {
        return jdbcTemplate.update(REPLAY_FAILED_SQL, timestamp(now), id);
    }

    /**
     * Outbox 表的时间列为 datetime(3)，租约比较必须与落库精度一致，否则纳秒会被截断导致条件失效。
     */
    private static Timestamp timestamp(Instant instant)
    {
        return Timestamp.from(instant.truncatedTo(ChronoUnit.MILLIS));
    }

    private HotelOutboxEvent mapRow(ResultSet rs, int rowNum) throws SQLException
    {
        return new HotelOutboxEvent(rs.getLong("id"), rs.getObject("tenant_id", Long.class), rs.getString("trace_id"),
                rs.getString("event_id"), rs.getString("aggregate_type"), rs.getString("aggregate_id"),
                rs.getString("event_type"), rs.getString("payload"), rs.getInt("retry_count"));
    }
}

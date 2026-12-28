package com.ruoyi.hotel.platform.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 平台本地 Outbox。表结构沿用 DB V1.3，不增加事件版本/发生时间列；这些字段放在 payload JSON 中。
 */
@Repository
public class PlatformOutboxRepository
{
    private static final String INSERT_SQL = """
            INSERT INTO ht_event_outbox
                (id, tenant_id, merchant_id, store_id, operator_id, trace_id, event_id,
                 aggregate_type, aggregate_id, event_type, payload, publish_status, retry_count, create_time)
            VALUES (?, ?, NULL, NULL, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?)
            """;

    private static final String PENDING_SQL = """
            SELECT id, tenant_id, trace_id, event_id, aggregate_type, aggregate_id, event_type,
                   payload, retry_count
            FROM ht_event_outbox
            WHERE publish_status = 'PENDING'
              AND (next_retry_time IS NULL OR next_retry_time <= ?)
            ORDER BY create_time, id
            LIMIT ?
            """;

    private static final String MARK_SUCCESS_SQL = """
            UPDATE ht_event_outbox
            SET publish_status = 'SUCCESS', publish_time = ?
            WHERE id = ? AND publish_status = 'PENDING'
            """;

    private static final String MARK_RETRY_SQL = """
            UPDATE ht_event_outbox
            SET retry_count = ?, next_retry_time = ?
            WHERE id = ? AND publish_status = 'PENDING'
            """;

    private final JdbcTemplate jdbcTemplate;

    public PlatformOutboxRepository(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(long id, Long tenantId, Long operatorId, String traceId, String eventId,
            String aggregateType, String aggregateId, String eventType, String payload, Instant createdAt)
    {
        jdbcTemplate.update(INSERT_SQL, id, tenantId, operatorId, traceId, eventId, aggregateType,
                aggregateId, eventType, payload, Timestamp.from(createdAt));
    }

    public List<OutboxEvent> findPending(int limit, Instant now)
    {
        return jdbcTemplate.query(PENDING_SQL, (rs, rowNum) -> new OutboxEvent(
                rs.getLong("id"), rs.getLong("tenant_id"), rs.getString("trace_id"),
                rs.getString("event_id"), rs.getString("aggregate_type"), rs.getString("aggregate_id"),
                rs.getString("event_type"), rs.getString("payload"), rs.getInt("retry_count")),
                Timestamp.from(now), limit);
    }

    public int markPublished(long id, Instant publishedAt)
    {
        return jdbcTemplate.update(MARK_SUCCESS_SQL, Timestamp.from(publishedAt), id);
    }

    public int markRetry(long id, int retryCount, Instant nextRetryTime)
    {
        return jdbcTemplate.update(MARK_RETRY_SQL, retryCount, Timestamp.from(nextRetryTime), id);
    }
}

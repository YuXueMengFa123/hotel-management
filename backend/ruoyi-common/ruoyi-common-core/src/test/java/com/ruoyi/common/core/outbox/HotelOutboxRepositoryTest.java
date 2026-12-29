package com.ruoyi.common.core.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class HotelOutboxRepositoryTest
{
    private JdbcTemplate jdbcTemplate;
    private HotelOutboxRepository repository;
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp()
    {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:outbox-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE ht_event_outbox (
                  id BIGINT PRIMARY KEY,
                  tenant_id BIGINT NULL,
                  merchant_id BIGINT NULL,
                  store_id BIGINT NULL,
                  operator_id BIGINT NULL,
                  trace_id VARCHAR(128) NOT NULL,
                  event_id VARCHAR(128) NOT NULL,
                  aggregate_type VARCHAR(64) NOT NULL,
                  aggregate_id VARCHAR(128) NOT NULL,
                  event_type VARCHAR(128) NOT NULL,
                  payload CLOB NOT NULL,
                  publish_status VARCHAR(16) NOT NULL,
                  retry_count INT NOT NULL,
                  next_retry_time TIMESTAMP NULL,
                  publish_time TIMESTAMP NULL,
                  create_time TIMESTAMP NOT NULL,
                  CONSTRAINT uk_outbox_event_id UNIQUE (event_id)
                )
                """);
        repository = new HotelOutboxRepository(jdbcTemplate);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void insertIsCommittedWithTheLocalTransactionAndRejectsDuplicateEventIds()
    {
        Instant now = Instant.now();
        transactionTemplate.executeWithoutResult(status -> repository.insert(1L, 1001L, 7L, "trace-1",
                "event-1", "TENANT", "1001", "TENANT_STATUS_CHANGED", "{\"data\":{}}", now));

        assertEquals(1, count());
        List<HotelOutboxEvent> pending = repository.findPending(10, now.plusSeconds(1));
        assertEquals(1, pending.size());
        assertEquals("event-1", pending.get(0).eventId());
        assertEquals(7L, jdbcTemplate.queryForObject("SELECT operator_id FROM ht_event_outbox WHERE id = 1", Long.class));

        assertThrows(DataIntegrityViolationException.class, () -> transactionTemplate.executeWithoutResult(status ->
                repository.insert(2L, 1001L, 7L, "trace-2", "event-1", "TENANT", "1002",
                        "TENANT_STATUS_CHANGED", "{\"data\":{}}", now)));
        assertEquals(1, count());
    }

    @Test
    void rollbackRemovesTheOutboxRowTogetherWithTheBusinessTransaction()
    {
        assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status ->
        {
            repository.insert(10L, 1001L, null, "trace-10", "event-10", "TENANT", "1001",
                    "TENANT_STATUS_CHANGED", "{\"data\":{}}", Instant.now());
            throw new IllegalStateException("business failure rolls back outbox");
        }));
        assertEquals(0, count());
    }

    @Test
    void retryMovesTheEventIntoTheFutureAndPublishMarksItSuccessful()
    {
        Instant now = Instant.now();
        repository.insert(20L, null, 1L, "trace-20", "event-20", "TENANT", "1001",
                "TENANT_STATUS_CHANGED", "{\"data\":{}}", now.minusSeconds(1));

        List<HotelOutboxEvent> initial = repository.findPending(10, now);
        assertEquals(1, initial.size());
        assertEquals(1, repository.markRetry(20L, 1, now.plusSeconds(30)));
        assertTrue(repository.findPending(10, now.plusSeconds(10)).isEmpty());
        List<HotelOutboxEvent> retried = repository.findPending(10, now.plusSeconds(31));
        assertEquals(1, retried.size());
        assertEquals(1, retried.get(0).retryCount());

        assertEquals(1, repository.markPublished(20L, now.plusSeconds(32)));
        assertTrue(repository.findPending(10, now.plusSeconds(33)).isEmpty());
        assertEquals(0, repository.markPublished(20L, now.plusSeconds(34)));
        Integer published = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_event_outbox WHERE publish_status = 'SUCCESS'",
                Integer.class);
        assertEquals(1, published);
    }

    private int count()
    {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_event_outbox", Integer.class);
        assertFalse(count == null);
        return count;
    }
}

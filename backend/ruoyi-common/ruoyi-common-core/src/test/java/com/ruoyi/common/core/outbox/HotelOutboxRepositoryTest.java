package com.ruoyi.common.core.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
        transactionTemplate = new TransactionTemplate(transactionManager);
        repository = new HotelOutboxRepository(jdbcTemplate, transactionManager);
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

    @Test
    void claimLeasesRowsUntilExpiryAndOnlyLeaseOwnerCanMarkSuccess()
    {
        Instant now = Instant.now();
        repository.insert(30L, 1001L, 1L, "trace-30", "event-30", "TENANT", "1001",
                "TENANT_STATUS_CHANGED", "{\"data\":{}}", now.minusSeconds(1));
        Instant leaseUntil = now.plusSeconds(60);

        List<HotelOutboxEvent> claimed = repository.claimPending(10, now, leaseUntil);
        assertEquals(1, claimed.size());
        assertEquals(30L, claimed.get(0).id());
        assertTrue(repository.claimPending(10, now.plusSeconds(1), leaseUntil).isEmpty());

        Instant nextLease = leaseUntil.plusSeconds(60);
        List<HotelOutboxEvent> reclaimed = repository.claimPending(10, leaseUntil.plusSeconds(1), nextLease);
        assertEquals(1, reclaimed.size());
        assertEquals(0, repository.markPublished(30L, now.plusSeconds(2), leaseUntil));
        assertEquals(1, repository.markPublished(30L, now.plusSeconds(2), nextLease));
        assertTrue(repository.findPending(10, now.plusSeconds(600)).isEmpty());
    }

    @Test
    void failedEventsAreExcludedFromClaimsAndCanBeReplayed()
    {
        Instant now = Instant.now();
        repository.insert(40L, null, 1L, "trace-40", "event-40", "TENANT", "1001",
                "TENANT_STATUS_CHANGED", "{\"data\":{}}", now.minusSeconds(1));
        Instant leaseUntil = now.plusSeconds(60);
        assertEquals(1, repository.claimPending(10, now, leaseUntil).size());
        assertEquals(0, repository.markFailed(40L, 10, leaseUntil.plusSeconds(1)));
        assertEquals(1, repository.markFailed(40L, 10, leaseUntil));

        assertTrue(repository.claimPending(10, now.plusSeconds(3600), leaseUntil).isEmpty());
        assertEquals(1, repository.findFailed(10).size());
        assertEquals(1, repository.replayFailed(40L, now));
        assertEquals(0, repository.replayFailed(40L, now.plusSeconds(1)));
        assertEquals(1, repository.claimPending(10, now.plusSeconds(2), leaseUntil).size());
    }

    @Test
    void concurrentWorkersNeverReceiveTheSameClaimedRowWithinOneLeaseWindow() throws Exception
    {
        Instant now = Instant.now();
        for (long id = 100; id < 130; id++)
        {
            repository.insert(id, 1001L, 1L, "trace-" + id, "event-" + id, "TENANT", "1001",
                    "TENANT_STATUS_CHANGED", "{\"data\":{}}", now.minusSeconds(1));
        }
        Instant leaseUntil = now.plusSeconds(120);
        Set<Long> claimedIds = ConcurrentHashMap.newKeySet();
        List<Long> duplicated = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try
        {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int worker = 0; worker < 4; worker++)
            {
                futures.add(pool.submit(() ->
                {
                    start.await(5, TimeUnit.SECONDS);
                    int count = 0;
                    while (true)
                    {
                        List<HotelOutboxEvent> batch = repository.claimPending(5, now, leaseUntil);
                        if (batch.isEmpty())
                        {
                            return count;
                        }
                        for (HotelOutboxEvent event : batch)
                        {
                            if (!claimedIds.add(event.id()))
                            {
                                duplicated.add(event.id());
                            }
                            count++;
                        }
                    }
                }));
            }
            start.countDown();
            int total = 0;
            for (Future<Integer> future : futures)
            {
                total += future.get(15, TimeUnit.SECONDS);
            }
            assertEquals(30, total);
            assertEquals(30, claimedIds.size());
            assertTrue(duplicated.isEmpty());
            assertTrue(repository.claimPending(10, now.plusSeconds(1), leaseUntil).isEmpty());
        }
        finally
        {
            pool.shutdownNow();
        }
    }

    private int count()
    {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_event_outbox", Integer.class);
        assertFalse(count == null);
        return count;
    }
}

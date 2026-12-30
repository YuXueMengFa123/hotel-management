package com.ruoyi.common.core.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.event.HotelEventSigner;

class HotelOutboxPublisherTest
{
    private final ObjectMapper objectMapper = new ObjectMapper();
    private InMemoryRepository repository;
    private HotelEventSigner signer;

    @BeforeEach
    void setUp() throws Exception
    {
        repository = new InMemoryRepository();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        KeyPair keyPair = generator.generateKeyPair();
        signer = new HotelEventSigner("hotel-test", "key-1", keyPair.getPrivate());
    }

    @Test
    void publishesSignedEventOnceAndMarksItSuccessful()
    {
        repository.rows.add(row(1L, "event-1", 1001L, 0));
        AtomicReference<String> sentTopic = new AtomicReference<>();
        AtomicReference<String> sentPayload = new AtomicReference<>();
        HotelOutboxTransport transport = (topic, signed) ->
        {
            sentTopic.set(topic);
            sentPayload.set(signed);
        };

        publisher(transport).publishPending();

        assertEquals("hotel-events", sentTopic.get());
        assertNotNull(sentPayload.get());
        assertEquals(3, sentPayload.get().split("\\.").length);
        assertEquals(1, repository.published);
        assertEquals(0, repository.retried);
        assertTrue(repository.rows.isEmpty());
    }

    @Test
    void transportFailureIncrementsRetryWithoutDroppingTheEvent()
    {
        repository.rows.add(row(2L, "event-2", null, 0));
        HotelOutboxTransport transport = (topic, signed) ->
        {
            throw new IllegalStateException("broker unavailable");
        };

        publisher(transport).publishPending();

        assertEquals(0, repository.published);
        assertEquals(1, repository.retried);
        assertEquals(1, repository.rows.get(0).retryCount());
        assertNotNull(repository.nextRetryTime);
    }

    @Test
    void missingTransportKeepsEventsPendingWithoutThrowing()
    {
        repository.rows.add(row(3L, "event-3", 1001L, 0));
        publisher(null).publishPending();

        assertEquals(0, repository.published);
        assertEquals(0, repository.retried);
        assertEquals(1, repository.rows.size());
    }

    @Test
    void marksEventFailedAfterMaximumRetryThreshold()
    {
        repository.rows.add(row(4L, "event-4", 1001L, 1));
        HotelOutboxTransport transport = (topic, signed) ->
        {
            throw new IllegalStateException("broker unavailable");
        };

        publisher(transport, 2).publishPending();

        assertEquals(0, repository.published);
        assertEquals(1, repository.failed);
        assertEquals(0, repository.rows.size());
    }

    @SuppressWarnings("unchecked")
    private HotelOutboxPublisher publisher(HotelOutboxTransport transport)
    {
        return publisher(transport, 10);
    }

    @SuppressWarnings("unchecked")
    private HotelOutboxPublisher publisher(HotelOutboxTransport transport, int maxRetries)
    {
        ObjectProvider<HotelEventSigner> signerProvider = mock(ObjectProvider.class);
        when(signerProvider.getIfAvailable()).thenReturn(signer);
        ObjectProvider<HotelOutboxTransport> transportProvider = mock(ObjectProvider.class);
        when(transportProvider.getIfAvailable()).thenReturn(transport);
        return new HotelOutboxPublisher(repository, signerProvider, transportProvider, objectMapper,
                "hotel-events", "hotel-test", 50, maxRetries);
    }

    private HotelOutboxEvent row(long id, String eventId, Long tenantId, int retryCount)
    {
        String payload = "{\"eventId\":\"" + eventId + "\",\"eventType\":\"MEMBERSHIP_ROLE_GRANTED\","
                + "\"eventVersion\":1,\"occurredAt\":\"2026-12-29T00:00:00Z\","
                + "\"sourceService\":\"hotel-test\",\"data\":{\"roleId\":3001}}";
        return new HotelOutboxEvent(id, tenantId, "trace-" + id, eventId, "MEMBERSHIP", "2002",
                "MEMBERSHIP_ROLE_GRANTED", payload, retryCount);
    }

    private static class InMemoryRepository extends HotelOutboxRepository
    {
        private final List<HotelOutboxEvent> rows = new ArrayList<>();
        private int published;
        private int retried;
        private int failed;
        private Instant nextRetryTime;

        InMemoryRepository()
        {
            super(null);
        }

        @Override
        public List<HotelOutboxEvent> findPending(int limit, Instant now)
        {
            return new ArrayList<>(rows.subList(0, Math.min(limit, rows.size())));
        }

        @Override
        public List<HotelOutboxEvent> claimPending(int limit, Instant now, Instant leaseUntil)
        {
            return findPending(limit, now);
        }

        @Override
        public int markPublished(long id, Instant publishedAt)
        {
            published++;
            rows.removeIf(row -> row.id() == id);
            return 1;
        }

        @Override
        public int markPublished(long id, Instant publishedAt, Instant leaseUntil)
        {
            return markPublished(id, publishedAt);
        }

        @Override
        public int markRetry(long id, int retryCount, Instant nextRetry)
        {
            retried++;
            nextRetryTime = nextRetry;
            rows.replaceAll(row -> row.id() == id
                    ? new HotelOutboxEvent(row.id(), row.tenantId(), row.traceId(), row.eventId(),
                            row.aggregateType(), row.aggregateId(), row.eventType(), row.payload(), retryCount)
                    : row);
            return 1;
        }

        @Override
        public int markRetry(long id, int retryCount, Instant nextRetry, Instant leaseUntil)
        {
            return markRetry(id, retryCount, nextRetry);
        }

        @Override
        public int markFailed(long id, int retryCount, Instant leaseUntil)
        {
            failed++;
            rows.removeIf(row -> row.id() == id);
            return 1;
        }
    }
}

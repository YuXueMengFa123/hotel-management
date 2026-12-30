package com.ruoyi.common.core.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.event.HotelEvent;
import com.ruoyi.common.core.event.HotelEventSigner;

/**
 * 公共 Outbox 发布器：按本地事务落库的事件行签名后发送到具体传输实现。
 * 仅在各服务配置了事件签名器、传输实现且显式开启发布时装配。
 */
public class HotelOutboxPublisher
{
    private static final Logger log = LoggerFactory.getLogger(HotelOutboxPublisher.class);

    public static final int DEFAULT_MAX_RETRIES = 10;
    private static final long LEASE_SECONDS = 300L;

    private final HotelOutboxRepository outboxRepository;
    private final ObjectProvider<HotelEventSigner> eventSigner;
    private final ObjectProvider<HotelOutboxTransport> transport;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final String sourceService;
    private final int batchSize;
    private final int maxRetries;

    public HotelOutboxPublisher(HotelOutboxRepository outboxRepository,
            ObjectProvider<HotelEventSigner> eventSigner, ObjectProvider<HotelOutboxTransport> transport,
            ObjectMapper objectMapper, String topic, String sourceService, int batchSize, int maxRetries)
    {
        this.outboxRepository = outboxRepository;
        this.eventSigner = eventSigner;
        this.transport = transport;
        this.objectMapper = objectMapper;
        this.topic = topic == null || topic.isBlank() ? "hotel-events" : topic;
        this.sourceService = sourceService;
        this.batchSize = batchSize < 1 || batchSize > 500 ? 50 : batchSize;
        this.maxRetries = maxRetries < 1 ? DEFAULT_MAX_RETRIES : maxRetries;
    }

    @Scheduled(fixedDelayString = "${hotel.outbox.publish-interval-ms:1000}")
    public void publishPending()
    {
        HotelEventSigner signer = eventSigner.getIfAvailable();
        HotelOutboxTransport outboxTransport = transport.getIfAvailable();
        if (signer == null || outboxTransport == null)
        {
            log.warn("Event signer or Outbox transport is unavailable; pending outbox events are kept");
            return;
        }
        Instant now = Instant.now();
        Instant leaseUntil = now.plusSeconds(LEASE_SECONDS);
        List<HotelOutboxEvent> pending = outboxRepository.claimPending(batchSize, now, leaseUntil);
        for (HotelOutboxEvent event : pending)
        {
            publish(signer, outboxTransport, event, now, leaseUntil);
        }
    }

    private void publish(HotelEventSigner signer, HotelOutboxTransport outboxTransport,
            HotelOutboxEvent row, Instant now, Instant leaseUntil)
    {
        try
        {
            HotelEvent event = toEvent(row, now);
            outboxTransport.send(topic, signer.sign(event));
            int updated = outboxRepository.markPublished(row.id(), Instant.now(), leaseUntil);
            if (updated == 0)
            {
                log.warn("Outbox event {} was published but its lease was no longer owned; check for a duplicate delivery",
                        row.id());
            }
        }
        catch (Exception e)
        {
            int retryCount = row.retryCount() + 1;
            if (retryCount >= maxRetries)
            {
                int updated = outboxRepository.markFailed(row.id(), retryCount, leaseUntil);
                if (updated == 0)
                {
                    log.warn("Outbox event {} lease was lost while marking FAILED; another worker may own it", row.id());
                }
                log.error("Outbox event {} ({}) reached max retries; marked FAILED for manual replay: {}",
                        row.id(), row.eventType(), e.getMessage());
            }
            else
            {
                long delaySeconds = Math.min(300L, 1L << Math.min(retryCount, 8));
                int updated = outboxRepository.markRetry(row.id(), retryCount,
                        Instant.now().plusSeconds(delaySeconds), leaseUntil);
                if (updated == 0)
                {
                    log.warn("Outbox event {} lease was lost while scheduling retry; another worker may own it",
                            row.id());
                }
                log.warn("Failed to publish outbox event {} ({}), retry {} in {}s: {}", row.id(), row.eventType(),
                        retryCount, delaySeconds, e.getMessage());
            }
        }
    }

    private HotelEvent toEvent(HotelOutboxEvent row, Instant now) throws Exception
    {
        JsonNode envelope = objectMapper.readTree(row.payload());
        int version = envelope.path("eventVersion").asInt(1);
        String occurredAt = envelope.path("occurredAt").asText(now.toString());
        String eventSource = envelope.path("sourceService").asText(sourceService);
        JsonNode data = envelope.path("data");
        Map<String, Object> payload = data.isObject()
                ? objectMapper.convertValue(data, new TypeReference<Map<String, Object>>()
                {
                })
                : Map.of();
        return new HotelEvent(row.eventId(), row.eventType(), version, occurredAt, row.traceId(),
                row.tenantId(), eventSource, row.aggregateType(), row.aggregateId(), payload,
                row.tenantId() == null);
    }
}

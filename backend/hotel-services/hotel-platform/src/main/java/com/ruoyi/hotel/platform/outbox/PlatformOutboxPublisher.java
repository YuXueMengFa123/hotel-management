package com.ruoyi.hotel.platform.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.event.HotelEvent;
import com.ruoyi.common.core.event.HotelEventSigner;
import com.ruoyi.hotel.platform.repository.OutboxEvent;
import com.ruoyi.hotel.platform.repository.PlatformOutboxRepository;

/**
 * 从本地 Outbox 取待发布事件，发布时计算 EdDSA JWS，并同步到 RocketMQ。
 */
@Component
public class PlatformOutboxPublisher
{
    private static final Logger log = LoggerFactory.getLogger(PlatformOutboxPublisher.class);
    private static final int BATCH_SIZE = 50;

    private final PlatformOutboxRepository outboxRepository;
    private final ObjectProvider<HotelEventSigner> eventSigner;
    private final ObjectProvider<RocketMQTemplate> rocketMQTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;

    @Autowired
    public PlatformOutboxPublisher(PlatformOutboxRepository outboxRepository,
            ObjectProvider<HotelEventSigner> eventSigner, ObjectProvider<RocketMQTemplate> rocketMQTemplate,
            ObjectMapper objectMapper, @Value("${hotel.event.topic:hotel-events}") String topic)
    {
        this.outboxRepository = outboxRepository;
        this.eventSigner = eventSigner;
        this.rocketMQTemplate = rocketMQTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${hotel.event.publish-interval-ms:1000}")
    public void publishPending()
    {
        HotelEventSigner signer = eventSigner.getIfAvailable();
        RocketMQTemplate mq = rocketMQTemplate.getIfAvailable();
        if (signer == null || mq == null)
        {
            log.warn("Event signer or RocketMQTemplate is unavailable; pending outbox events are kept");
            return;
        }
        Instant now = Instant.now();
        List<OutboxEvent> pending = outboxRepository.findPending(BATCH_SIZE, now);
        for (OutboxEvent event : pending)
        {
            publish(signer, mq, event, now);
        }
    }

    private void publish(HotelEventSigner signer, RocketMQTemplate mq, OutboxEvent row, Instant now)
    {
        try
        {
            HotelEvent event = toEvent(row, now);
            String signed = signer.sign(event);
            mq.syncSend(topic, signed);
            outboxRepository.markPublished(row.id(), Instant.now());
        }
        catch (Exception e)
        {
            int retryCount = row.retryCount() + 1;
            int maxRetries = 10;
            long delaySeconds = retryCount >= maxRetries
                    ? 86400L
                    : Math.min(300L, 1L << Math.min(retryCount, 8));
            outboxRepository.markRetry(row.id(), retryCount, Instant.now().plusSeconds(delaySeconds));
            if (retryCount >= maxRetries)
            {
                log.error("Outbox event {} ({}) reached manual retry threshold; kept PENDING and parked for 24h: {}",
                        row.id(), row.eventType(), e.getMessage());
            }
            else
            {
                log.warn("Failed to publish outbox event {} ({}), retry {} in {}s: {}", row.id(), row.eventType(),
                        retryCount, delaySeconds, e.getMessage());
            }
        }
    }

    private HotelEvent toEvent(OutboxEvent row, Instant now) throws Exception
    {
        JsonNode envelope = objectMapper.readTree(row.payload());
        int version = envelope.path("eventVersion").asInt(1);
        String occurredAt = envelope.path("occurredAt").asText(now.toString());
        String sourceService = envelope.path("sourceService").asText("hotel-platform");
        JsonNode data = envelope.path("data");
        Map<String, Object> payload = data.isObject()
                ? objectMapper.convertValue(data, new TypeReference<Map<String, Object>>()
                {
                })
                : Map.of();
        return new HotelEvent(row.eventId(), row.eventType(), version, occurredAt, row.traceId(),
                row.tenantId(), sourceService, row.aggregateType(), row.aggregateId(), payload,
                row.tenantId() == null);
    }
}

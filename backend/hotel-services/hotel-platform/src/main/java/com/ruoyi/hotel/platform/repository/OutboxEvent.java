package com.ruoyi.hotel.platform.repository;

/**
 * ht_event_outbox 中待发布的本地事件。
 */
public record OutboxEvent(long id, Long tenantId, String traceId, String eventId, String aggregateType,
        String aggregateId, String eventType, String payload, int retryCount)
{
}

package com.ruoyi.common.core.outbox;

/**
 * ht_event_outbox 中待发布的本地事件行。表结构沿用 DB V1.3。
 */
public record HotelOutboxEvent(long id, Long tenantId, String traceId, String eventId,
        String aggregateType, String aggregateId, String eventType, String payload, int retryCount)
{
}

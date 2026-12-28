package com.ruoyi.common.core.event;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 领域事件的可签名载荷。事件必需字段全部由签名覆盖，消费者不得只信任业务体。
 */
public record HotelEvent(String eventId, String eventType, int eventVersion, String occurredAt,
        String traceId, Long tenantId, String sourceService, String aggregateType, String aggregateId,
        Map<String, Object> payload, boolean platformEvent)
{
    public HotelEvent
    {
        requireText(eventId, "eventId");
        requireText(eventType, "eventType");
        if (eventVersion < 1)
        {
            throw new IllegalArgumentException("eventVersion must be positive");
        }
        requireText(occurredAt, "occurredAt");
        requireText(traceId, "traceId");
        requireText(sourceService, "sourceService");
        requireText(aggregateType, "aggregateType");
        requireText(aggregateId, "aggregateId");
        if (tenantId == null && !platformEvent)
        {
            throw new IllegalArgumentException("Platform-level event must be explicitly marked");
        }
        if (tenantId != null && platformEvent)
        {
            throw new IllegalArgumentException("Tenant event cannot be marked as platform event");
        }
        payload = payload == null ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }

    private static void requireText(String value, String name)
    {
        if (value == null || value.isBlank())
        {
            throw new IllegalArgumentException("Event " + name + " is missing");
        }
    }
}

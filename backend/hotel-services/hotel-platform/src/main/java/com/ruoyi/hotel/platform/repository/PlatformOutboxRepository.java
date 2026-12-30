package com.ruoyi.hotel.platform.repository;

import java.time.Instant;
import org.springframework.stereotype.Repository;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;

/**
 * 平台本地 Outbox 写入入口，委托公共 Outbox 仓储，确保平台业务事务与公共发布器使用同一契约。
 * 表结构沿用 DB V1.3，不增加事件版本/发生时间列；这些字段放在 payload JSON 中。
 */
@Repository
public class PlatformOutboxRepository
{
    private final HotelOutboxRepository outboxRepository;

    public PlatformOutboxRepository(HotelOutboxRepository outboxRepository)
    {
        this.outboxRepository = outboxRepository;
    }

    public void insert(long id, Long tenantId, Long operatorId, String traceId, String eventId,
            String aggregateType, String aggregateId, String eventType, String payload, Instant createdAt)
    {
        outboxRepository.insert(id, tenantId, operatorId, traceId, eventId, aggregateType, aggregateId,
                eventType, payload, createdAt);
    }
}

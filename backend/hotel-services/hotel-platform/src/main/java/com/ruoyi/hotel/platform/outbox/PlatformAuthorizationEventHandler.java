package com.ruoyi.hotel.platform.outbox;

import java.time.Instant;
import java.util.function.Consumer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.event.HotelEvent;
import com.ruoyi.common.core.event.HotelEventVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.common.redis.service.HotelMqIdempotency;

/**
 * 消费领域事件前先验签和校验来源白名单，再显式恢复 SERVICE 上下文；不依赖 MQ 线程自带状态。
 */
@Component
public class PlatformAuthorizationEventHandler
{
    private static final Logger log = LoggerFactory.getLogger(PlatformAuthorizationEventHandler.class);

    private final HotelEventVerifier verifier;

    private final ObjectProvider<HotelMqIdempotency> idempotencyProvider;

    private final String consumerGroup;

    public PlatformAuthorizationEventHandler(HotelEventVerifier verifier)
    {
        this(verifier, null, "hotel-platform-consumer");
    }

    @Autowired
    public PlatformAuthorizationEventHandler(HotelEventVerifier verifier,
            ObjectProvider<HotelMqIdempotency> idempotencyProvider,
            @Value("${hotel.event.consumer-group:hotel-platform-consumer}") String consumerGroup)
    {
        this.verifier = verifier;
        this.idempotencyProvider = idempotencyProvider;
        this.consumerGroup = consumerGroup == null || consumerGroup.isBlank()
                ? "hotel-platform-consumer" : consumerGroup;
    }

    public void handle(String signedEvent)
    {
        handle(signedEvent, event -> log.info(
                "Verified platform event type={} eventId={} tenantId={} traceId={}",
                event.eventType(), event.eventId(), event.tenantId(), event.traceId()));
    }

    void handle(String signedEvent, Consumer<HotelEvent> action)
    {
        HotelEvent event = verifier.verify(signedEvent);
        TenantContext context = new TenantContext(PrincipalType.SERVICE, event.tenantId(), null, null,
                event.traceId(), null, event.sourceService(), event.sourceService(),
                Instant.now().getEpochSecond() + 300);
        String previousTraceId = MDC.get("traceId");
        MDC.put("traceId", event.traceId());
        try
        {
            HotelMqIdempotency idempotency = idempotencyProvider == null ? null
                    : idempotencyProvider.getIfAvailable();
            TenantContextHolder.runWith(context, () -> {
                if (idempotency == null)
                {
                    action.accept(event);
                    return;
                }
                boolean first = idempotency.executeOnce(consumerGroup, event.eventId(),
                        () -> action.accept(event));
                if (!first)
                {
                    log.info("Ignore duplicate platform event type={} eventId={} traceId={}",
                            event.eventType(), event.eventId(), event.traceId());
                }
            });
        }
        finally
        {
            if (previousTraceId == null)
            {
                MDC.remove("traceId");
            }
            else
            {
                MDC.put("traceId", previousTraceId);
            }
        }
    }
}

package com.ruoyi.hotel.platform.outbox;

import java.time.Instant;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.event.HotelEvent;
import com.ruoyi.common.core.event.HotelEventVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;

/**
 * 消费领域事件前先验签和校验来源白名单，再显式恢复 SERVICE 上下文；不依赖 MQ 线程自带状态。
 */
@Component
public class PlatformAuthorizationEventHandler
{
    private static final Logger log = LoggerFactory.getLogger(PlatformAuthorizationEventHandler.class);

    private final HotelEventVerifier verifier;

    public PlatformAuthorizationEventHandler(HotelEventVerifier verifier)
    {
        this.verifier = verifier;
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
            TenantContextHolder.runWith(context, () -> action.accept(event));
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

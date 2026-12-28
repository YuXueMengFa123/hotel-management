package com.ruoyi.hotel.platform.outbox;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 监听入口；验签失败交由 RocketMQ 重试，验签成功才进入事件处理。
 */
@Component
@RocketMQMessageListener(
        topic = "${hotel.event.topic:hotel-events}",
        consumerGroup = "${hotel.event.consumer-group:hotel-platform-consumer}")
public class PlatformAuthorizationEventListener implements RocketMQListener<String>
{
    private final PlatformAuthorizationEventHandler handler;

    public PlatformAuthorizationEventListener(PlatformAuthorizationEventHandler handler)
    {
        this.handler = handler;
    }

    @Override
    public void onMessage(String message)
    {
        handler.handle(message);
    }
}

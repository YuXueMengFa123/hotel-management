package com.ruoyi.hotel.platform.outbox;

import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.outbox.HotelOutboxTransport;

/**
 * 平台服务把公共 Outbox 发布器签好名的事件同步发送到 RocketMQ。
 */
@Component
public class PlatformRocketMqOutboxTransport implements HotelOutboxTransport
{
    private final RocketMQTemplate rocketMQTemplate;

    public PlatformRocketMqOutboxTransport(RocketMQTemplate rocketMQTemplate)
    {
        this.rocketMQTemplate = rocketMQTemplate;
    }

    @Override
    public void send(String topic, String signedEvent)
    {
        rocketMQTemplate.syncSend(topic, signedEvent);
    }
}

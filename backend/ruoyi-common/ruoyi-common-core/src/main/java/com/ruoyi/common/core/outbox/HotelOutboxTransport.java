package com.ruoyi.common.core.outbox;

/**
 * 各服务可选的 Outbox 传输实现（例如 RocketMQTemplate 封装）。
 * 公共模块不直接绑定具体消息中间件，由接入服务提供 Bean。
 */
@FunctionalInterface
public interface HotelOutboxTransport
{
    void send(String topic, String signedEvent);
}

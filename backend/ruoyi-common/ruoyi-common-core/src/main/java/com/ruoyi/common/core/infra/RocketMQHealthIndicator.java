package com.ruoyi.common.core.infra;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;

/**
 * RocketMQ 健康检查：对配置的 name-server 做受控 TCP 探测，不加载业务消息与凭证。
 */
public class RocketMQHealthIndicator extends AbstractHealthIndicator
{
    private final String nameServer;
    private final int timeoutMillis;

    public RocketMQHealthIndicator(String nameServer, int timeoutMillis)
    {
        this.nameServer = nameServer;
        this.timeoutMillis = Math.max(100, timeoutMillis);
    }

    @Override
    protected void doHealthCheck(Health.Builder builder)
    {
        String[] addresses = nameServer == null ? new String[0] : nameServer.split(";");
        for (String raw : addresses)
        {
            String address = raw.trim();
            if (address.isEmpty())
            {
                continue;
            }
            int separator = address.lastIndexOf(':');
            if (separator <= 0 || separator == address.length() - 1)
            {
                continue;
            }
            try
            {
                String host = address.substring(0, separator);
                if (host.startsWith("[") && host.endsWith("]"))
                {
                    host = host.substring(1, host.length() - 1);
                }
                int port = Integer.parseInt(address.substring(separator + 1));
                try (Socket socket = new Socket())
                {
                    socket.connect(new InetSocketAddress(host, port), timeoutMillis);
                    builder.up().withDetail("checkedEndpoint", address);
                    return;
                }
            }
            catch (Exception ignored)
            {
                // 继续探测下一个 name-server 地址
            }
        }
        builder.down().withDetail("configuredEndpoints", Arrays.stream(addresses).map(String::trim)
                .filter(s -> !s.isEmpty()).count());
    }
}

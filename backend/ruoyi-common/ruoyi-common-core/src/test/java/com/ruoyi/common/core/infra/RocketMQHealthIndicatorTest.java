package com.ruoyi.common.core.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.net.ServerSocket;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Status;

class RocketMQHealthIndicatorTest
{
    @Test
    void reportsUpWhenAnyNameServerIsReachable() throws Exception
    {
        try (ServerSocket server = new ServerSocket(0))
        {
            RocketMQHealthIndicator indicator = new RocketMQHealthIndicator(
                    "127.0.0.1:1;127.0.0.1:" + server.getLocalPort(), 500);
            assertEquals(Status.UP, indicator.health().getStatus());
        }
    }

    @Test
    void reportsDownWhenAllNameServersAreUnreachable() throws Exception
    {
        int unusedPort;
        try (ServerSocket server = new ServerSocket(0))
        {
            unusedPort = server.getLocalPort();
        }
        RocketMQHealthIndicator indicator = new RocketMQHealthIndicator("127.0.0.1:" + unusedPort, 300);
        assertEquals(Status.DOWN, indicator.health().getStatus());
    }
}

package com.ruoyi.gateway.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import com.ruoyi.common.core.constant.SecurityConstants;
import reactor.core.publisher.Mono;

class HotelHeaderSanitizerTest
{
    @Test
    void removesInternalIdentityHeadersButKeepsAuthorization()
    {
        ServerHttpRequest request = MockServerHttpRequest.get("/api/orders")
                .header("Authorization", "Bearer user-token")
                .header("X-Hotel-Context", "forged")
                .header("X-Hotel-Trace", "forged")
                .header("X-Tenant-Id", "99")
                .header("x-tenant-context", "forged")
                .header(SecurityConstants.FROM_SOURCE, "inner")
                .header("user_key", "forged")
                .header("user_id", "99")
                .header("username", "admin")
                .header("tenant_id", "99")
                .header("membership_id", "99")
                .header("tenant_ver", "99")
                .header("membership_ver", "99")
                .build();

        ServerHttpRequest sanitized = HotelHeaderSanitizer.sanitize(request);
        HttpHeaders headers = sanitized.getHeaders();

        assertEquals("Bearer user-token", headers.getFirst("Authorization"));
        assertFalse(headers.containsKey("X-Hotel-Context"));
        assertFalse(headers.containsKey("X-Hotel-Trace"));
        assertFalse(headers.containsKey("X-Tenant-Id"));
        assertFalse(headers.containsKey("x-tenant-context"));
        assertFalse(headers.containsKey(SecurityConstants.FROM_SOURCE));
        assertFalse(headers.containsKey("user_key"));
        assertFalse(headers.containsKey("user_id"));
        assertFalse(headers.containsKey("username"));
        assertFalse(headers.containsKey("tenant_id"));
        assertFalse(headers.containsKey("membership_id"));
        assertFalse(headers.containsKey("tenant_ver"));
        assertFalse(headers.containsKey("membership_ver"));
    }

    @Test
    void cleanupFilterRunsBeforeChainOnEveryPath()
    {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/captchaImage")
                .header("X-Hotel-Context", "forged")
                .header("from-source", "inner")
                .build());
        HotelHeaderCleanupFilter filter = new HotelHeaderCleanupFilter();
        AtomicReference<ServerHttpRequest> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current.getRequest());
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNull(forwarded.get().getHeaders().getFirst("X-Hotel-Context"));
        assertNull(forwarded.get().getHeaders().getFirst("from-source"));
    }
}

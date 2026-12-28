package com.ruoyi.common.core.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import jakarta.servlet.ServletException;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.ruoyi.common.core.constant.SecurityConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class HotelContextFilterTest
{
    private static final long NOW = Instant.now().getEpochSecond();

    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
        MDC.remove("traceId");
    }

    private static HotelContextClaims claims(String audience, String traceId)
    {
        return HotelContextClaims.builder()
                .version(1)
                .issuer("ruoyi-gateway")
                .audience(audience)
                .origin("ruoyi-gateway")
                .principalType(PrincipalType.USER)
                .tenantId(1001L)
                .membershipId(2001L)
                .userId(3001L)
                .traceId(traceId)
                .scope(new TenantScope("ALL_MERCHANT", Set.of(), Set.of()))
                .clientSource("ADMIN_WEB")
                .issuedAt(NOW)
                .expiresAt(NOW + 120)
                .build();
    }

    private static HotelContextVerifier verifier(KeyPair keyPair)
    {
        return new HotelContextVerifier(new HotelContextKeyRegistry(List.of(
                new HotelContextKey("gw-1", "ruoyi-gateway", keyPair.getPublic()))));
    }

    private static HotelContextFilter filter(HotelContextVerifier verifier)
    {
        return new HotelContextFilter(verifier, "hotel-platform",
                List.of("/actuator/**", "/health", "/error"));
    }

    private static MockHttpServletRequest request(String path)
    {
        return new MockHttpServletRequest("GET", path);
    }

    @Test
    void rejectsProtectedRequestWithoutContext() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter(verifier(keyPair)).doFilter(request("/internal/membership/user/1"), response,
                (request, response1) -> chainCalled.set(true));

        assertEquals(401, response.getStatus());
        assertFalse(chainCalled.get());
        assertTrue(response.getContentAsString().contains("\"code\":401"));
        assertNull(TenantContextHolder.get());
    }

    @Test
    void verifiesContextAndClearsAfterRequest() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        MockHttpServletRequest request = request("/internal/membership/user/1");
        request.addHeader(SecurityConstants.HOTEL_CONTEXT,
                signer.sign(claims("hotel-platform", "trace-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<TenantContext> seen = new AtomicReference<>();

        filter(verifier(keyPair)).doFilter(request, response, (req, res) -> {
            seen.set(TenantContextHolder.get());
            assertEquals("trace-1", MDC.get("traceId"));
        });

        assertEquals(200, response.getStatus());
        assertNotNull(seen.get());
        assertEquals(1001L, seen.get().tenantId());
        assertNull(TenantContextHolder.get());
        assertNull(MDC.get("traceId"));
    }

    @Test
    void rejectsInvalidContextWithoutCallingChain() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        MockHttpServletRequest request = request("/internal/membership/user/1");
        request.addHeader(SecurityConstants.HOTEL_CONTEXT, "invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter(verifier(keyPair)).doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertEquals(401, response.getStatus());
        assertFalse(chainCalled.get());
        assertNull(TenantContextHolder.get());
    }

    @Test
    void allowsPublicPathWithoutCreatingTenantContext() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();
        AtomicReference<TenantContext> seen = new AtomicReference<>();

        filter(verifier(keyPair)).doFilter(request("/actuator/health"), response, (req, res) -> {
            seen.set(TenantContextHolder.get());
            chainCalled.set(true);
        });

        assertEquals(200, response.getStatus());
        assertTrue(chainCalled.get());
        assertNull(seen.get());
        assertNull(TenantContextHolder.get());
    }

    @Test
    void logsCleanupOnExceptionPath() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        MockHttpServletRequest request = request("/internal/membership/user/1");
        request.addHeader(SecurityConstants.HOTEL_CONTEXT,
                signer.sign(claims("hotel-platform", "trace-exception")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        Logger logger = (Logger) LoggerFactory.getLogger(HotelContextFilter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try
        {
            assertThrows(ServletException.class, () -> filter(verifier(keyPair)).doFilter(request, response,
                    (req, res) -> {
                        throw new ServletException("handler failed");
                    }));
        }
        finally
        {
            logger.detachAppender(appender);
        }

        assertTrue(appender.list.stream().anyMatch(event ->
                event.getFormattedMessage().contains("租户上下文异常路径已清理")));
        assertNull(TenantContextHolder.get());
        assertNull(MDC.get("traceId"));
    }

    @Test
    void clearsContextWhenHandlerThrows() throws Exception
    {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        MockHttpServletRequest request = request("/internal/membership/user/1");
        request.addHeader(SecurityConstants.HOTEL_CONTEXT,
                signer.sign(claims("hotel-platform", "trace-1")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(ServletException.class, () -> filter(verifier(keyPair)).doFilter(request, response,
                (req, res) -> {
                    assertNotNull(TenantContextHolder.get());
                    throw new ServletException("handler failed");
                }));
        assertNull(TenantContextHolder.get());
        assertNull(MDC.get("traceId"));
    }
}

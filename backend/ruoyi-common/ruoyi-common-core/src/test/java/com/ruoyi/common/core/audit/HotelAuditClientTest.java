package com.ruoyi.common.core.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.sun.net.httpserver.HttpServer;

class HotelAuditClientTest
{
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void postsSignedServiceContextAndReturnsAuditId() throws Exception
    {
        TestServer server = new TestServer(200, response(200, "9876"));
        try
        {
            HotelAuditClient client = new HotelAuditClient(server.url(), signer());
            Long id = client.record(event("trace-1"));

            assertEquals(9876L, id);
            assertEquals(1, server.requests.get());
            JsonNode claims = payload(server.context.get());
            assertEquals("SERVICE", claims.path("principalType").asText());
            assertEquals("hotel-ops", claims.path("aud").asText());
            assertEquals("ruoyi-auth", claims.path("iss").asText());
            assertEquals(9L, claims.path("userId").asLong());
            assertEquals("trace-1", claims.path("traceId").asText());
            assertTrue(server.body.get().contains("\"requestId\":\"trace-1\""));
        }
        finally
        {
            server.close();
        }
    }

    @Test
    void missingRequestIdFailsBeforeCallingServer() throws Exception
    {
        TestServer server = new TestServer(200, response(200, "1"));
        try
        {
            HotelAuditClient client = new HotelAuditClient(server.url(), signer());
            ServiceException ex = assertThrows(ServiceException.class, () -> client.record(event(" ")));
            assertEquals(400, ex.getCode());
            assertEquals(0, server.requests.get());
        }
        finally
        {
            server.close();
        }
    }

    @Test
    void nonSuccessBusinessResponseFailsClosedWith503() throws Exception
    {
        TestServer server = new TestServer(200, response(500, "null"));
        try
        {
            HotelAuditClient client = new HotelAuditClient(server.url(), signer());
            ServiceException ex = assertThrows(ServiceException.class, () -> client.record(event("trace-2")));
            assertEquals(503, ex.getCode());
        }
        finally
        {
            server.close();
        }
    }

    @Test
    void httpErrorFailsClosedWith503() throws Exception
    {
        TestServer server = new TestServer(500, "internal error");
        try
        {
            HotelAuditClient client = new HotelAuditClient(server.url(), signer());
            ServiceException ex = assertThrows(ServiceException.class, () -> client.record(event("trace-3")));
            assertEquals(503, ex.getCode());
        }
        finally
        {
            server.close();
        }
    }

    @Test
    void missingSignerOrUrlFailsClosedWith503() throws Exception
    {
        TestServer server = new TestServer(200, response(200, "1"));
        try
        {
            ServiceException noSigner = assertThrows(ServiceException.class,
                    () -> new HotelAuditClient(server.url(), null).record(event("trace-4")));
            assertEquals(503, noSigner.getCode());
            ServiceException noUrl = assertThrows(ServiceException.class,
                    () -> new HotelAuditClient(" ", signer()).record(event("trace-5")));
            assertEquals(503, noUrl.getCode());
            assertEquals(0, server.requests.get());
        }
        finally
        {
            server.close();
        }
    }

    @Test
    void nonNumericAuditIdInSuccessResponseReturnsNull() throws Exception
    {
        TestServer server = new TestServer(200, response(200, "{\"id\":999}"));
        try
        {
            HotelAuditClient client = new HotelAuditClient(server.url(), signer());
            assertEquals(null, client.record(event("trace-6")));
        }
        finally
        {
            server.close();
        }
    }

    private static AuditEvent event(String requestId)
    {
        AuditEvent event = new AuditEvent();
        event.setTenantId(1001L);
        event.setOperatorId(9L);
        event.setOperatorType("USER");
        event.setBusinessType("ACCESS_DENIED");
        event.setBusinessId("path");
        event.setAction("ACCESS");
        event.setRequestId(requestId);
        event.setResultStatus("DENIED");
        event.setDetail(new LinkedHashMap<>(Map.of("reason", "missing permission")));
        return event;
    }

    private static HotelContextSigner signer() throws Exception
    {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        KeyPair pair = generator.generateKeyPair();
        return new HotelContextSigner("ruoyi-auth", "auth-test", pair.getPrivate());
    }

    private static String response(int code, String dataJson) throws Exception
    {
        return "{\"code\":" + code + ",\"msg\":\"result\",\"data\":" + dataJson + "}";
    }

    private static JsonNode payload(String token) throws Exception
    {
        assertNotNull(token);
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length);
        return MAPPER.readTree(Base64.getUrlDecoder().decode(parts[1]));
    }

    private static final class TestServer implements AutoCloseable
    {
        final AtomicInteger requests = new AtomicInteger();
        final AtomicReference<String> context = new AtomicReference<>();
        final AtomicReference<String> body = new AtomicReference<>();
        final HttpServer server;

        TestServer(int status, String responseBody) throws IOException
        {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/audit/events", exchange -> {
                requests.incrementAndGet();
                context.set(exchange.getRequestHeaders().getFirst(SecurityConstants.HOTEL_CONTEXT));
                body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
        }

        String url()
        {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/internal/audit/events";
        }

        @Override
        public void close()
        {
            server.stop(0);
        }
    }
}

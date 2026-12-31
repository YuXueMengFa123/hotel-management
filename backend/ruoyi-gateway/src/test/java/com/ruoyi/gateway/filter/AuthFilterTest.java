package com.ruoyi.gateway.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.constant.Constants;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.utils.JwtUtils;
import com.ruoyi.common.redis.service.RedisService;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.gateway.config.properties.HotelGatewayProperties;
import com.ruoyi.gateway.config.properties.IgnoreWhiteProperties;
import com.ruoyi.system.api.model.LoginUser;
import reactor.core.publisher.Mono;

class AuthFilterTest
{
    private static KeyPair keyPair;

    private final RedisService redisService = mock(RedisService.class);
    private final TenantAuthzVersionService versionService = mock(TenantAuthzVersionService.class);
    private final IgnoreWhiteProperties ignoreWhite = new IgnoreWhiteProperties();
    private final HotelGatewayProperties gatewayProperties = new HotelGatewayProperties();
    private ObjectProvider<HotelContextSigner> signerProvider;
    private HotelContextSigner signer;
    private HotelAuditClient auditClient;
    private ObjectProvider<HotelAuditClient> auditProvider;

    @BeforeAll
    static void generateKeyPair() throws Exception
    {
        JwtUtils.configure("0123456789abcdef0123456789abcdef");
        keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    @BeforeEach
    void setUp()
    {
        ignoreWhite.setWhites(List.of("/captchaImage"));
        gatewayProperties.setContextTtlSeconds(120);
        gatewayProperties.setClientSource("ADMIN_WEB");
        signer = new HotelContextSigner("gateway", "gateway-key", keyPair.getPrivate());
        @SuppressWarnings("unchecked")
        ObjectProvider<HotelContextSigner> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(signer);
        signerProvider = provider;
        gatewayProperties.setPlatformPaths(List.of("/platform/tenants/**", "/platform/configs/**",
                "/platform/cities/**"));
        auditClient = mock(HotelAuditClient.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<HotelAuditClient> providerAudit = mock(ObjectProvider.class);
        when(providerAudit.getIfAvailable()).thenReturn(auditClient);
        auditProvider = providerAudit;
    }

    @Test
    void signsHotelUserContextAndDropsForgedHeaders()
    {
        LoginUser loginUser = tenantLoginUser();
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        when(versionService.getTenantVersion(10L)).thenReturn(3L);
        when(versionService.getMembershipVersion(10L, 20L)).thenReturn(4L);

        MockServerWebExchange exchange = exchange("/api/order/list", token(claimValues()), "hotel-platform");
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current);
            return Mono.empty();
        };

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties)
                .filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        var request = forwarded.get().getRequest();
        String contextToken = request.getHeaders().getFirst(SecurityConstants.HOTEL_CONTEXT);
        assertNotNull(contextToken);
        assertEquals("uk", request.getHeaders().getFirst(SecurityConstants.USER_KEY));
        assertEquals("7", request.getHeaders().getFirst(SecurityConstants.DETAILS_USER_ID));
        assertNull(request.getHeaders().getFirst("X-Tenant-Id"));
        assertNull(request.getHeaders().getFirst(SecurityConstants.FROM_SOURCE));

        HotelContextVerifier verifier = new HotelContextVerifier(new HotelContextKeyRegistry(
                List.of(new HotelContextKey("gateway-key", "gateway", keyPair.getPublic()))));
        HotelContextClaims claims = verifier.verify(contextToken, "hotel-platform");
        assertEquals(PrincipalType.USER, claims.principalType());
        assertEquals(10L, claims.tenantId());
        assertEquals(20L, claims.membershipId());
        assertEquals(7L, claims.userId());
        assertEquals("gateway", claims.origin());
        assertEquals("ADMIN_WEB", claims.clientSource());
        assertEquals("ALL_MERCHANT", claims.scope().type());
        assertEquals(Set.of(101L), claims.scope().merchantIds());
    }

    @Test
    void cleansWhitelistRequestsWithoutAuthentication()
    {
        MockServerWebExchange exchange = exchange("/captchaImage", null, null);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current);
            return Mono.empty();
        };

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties)
                .filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-Hotel-Context"));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst("X-Tenant-Id"));
        assertNull(forwarded.get().getRequest().getHeaders().getFirst(SecurityConstants.USER_KEY));
    }

    @Test
    void rejectsMissingCurrentTenantForHotelRoute()
    {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserid(7L);
        loginUser.setUsername("alice");
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);

        Map<String, Object> values = new HashMap<>();
        values.put(SecurityConstants.USER_KEY, "uk");
        values.put(SecurityConstants.DETAILS_USER_ID, 7L);
        values.put(SecurityConstants.DETAILS_USERNAME, "alice");
        MockServerWebExchange exchange = exchange("/api/order/list", token(values), "hotel-platform");

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties)
                .filter(exchange, mockChain()).block();

        assertEquals(403, bodyCode(exchange));
    }

    @Test
    void rejectsStaleTenantVersion()
    {
        LoginUser loginUser = tenantLoginUser();
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        when(versionService.getTenantVersion(10L)).thenReturn(99L);
        when(versionService.getMembershipVersion(10L, 20L)).thenReturn(4L);

        MockServerWebExchange exchange = exchange("/api/order/list", token(claimValues()), "hotel-platform");

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties)
                .filter(exchange, mockChain()).block();

        assertEquals(401, bodyCode(exchange));
    }

    @Test
    void failsClosedWhenSignerIsMissing()
    {
        LoginUser loginUser = tenantLoginUser();
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        when(versionService.getTenantVersion(10L)).thenReturn(3L);
        when(versionService.getMembershipVersion(10L, 20L)).thenReturn(4L);
        @SuppressWarnings("unchecked")
        ObjectProvider<HotelContextSigner> missingSigner = mock(ObjectProvider.class);

        MockServerWebExchange exchange = exchange("/api/order/list", token(claimValues()), "hotel-platform");

        new AuthFilter(ignoreWhite, redisService, versionService, missingSigner, gatewayProperties)
                .filter(exchange, mockChain()).block();

        assertEquals(503, bodyCode(exchange));
    }

    @Test
    void doesNotSignNonHotelRoutes()
    {
        LoginUser loginUser = tenantLoginUser();
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        MockServerWebExchange exchange = exchange("/api/user/list", token(claimValues()), "ruoyi-system");
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current);
            return Mono.empty();
        };

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties)
                .filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        assertNull(forwarded.get().getRequest().getHeaders()
                .getFirst(SecurityConstants.HOTEL_CONTEXT));
        assertEquals("uk", forwarded.get().getRequest().getHeaders()
                .getFirst(SecurityConstants.USER_KEY));
    }

    @Test
    void issuesPlatformContextForExplicitCrossTenantPermission()
    {
        LoginUser loginUser = tenantLoginUser();
        loginUser.setPermissions(Set.of(SecurityConstants.PLATFORM_CROSS_TENANT_PERMISSION,
                "platform:config:read"));
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        MockServerWebExchange exchange = exchange("/platform/tenants/1001", token(claimValues()),
                "hotel-platform");
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current);
            return Mono.empty();
        };

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties,
                auditProvider).filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        String contextToken = forwarded.get().getRequest().getHeaders()
                .getFirst(SecurityConstants.HOTEL_CONTEXT);
        assertNotNull(contextToken);
        HotelContextVerifier verifier = new HotelContextVerifier(new HotelContextKeyRegistry(
                List.of(new HotelContextKey("gateway-key", "gateway", keyPair.getPublic()))));
        HotelContextClaims claims = verifier.verify(contextToken, "hotel-platform");
        assertEquals(PrincipalType.PLATFORM, claims.principalType());
        assertEquals(7L, claims.userId());
        assertNull(claims.tenantId());
        assertNull(claims.membershipId());
        assertEquals(Set.of(SecurityConstants.PLATFORM_CROSS_TENANT_PERMISSION, "platform:config:read"),
                claims.permissions());
        assertEquals(true, claims.hasPermission("platform:config:read"));
    }

    @Test
    void issuesPlatformContextForWildcardSuperAdmin()
    {
        LoginUser loginUser = tenantLoginUser();
        loginUser.setPermissions(Set.of(Constants.ALL_PERMISSION));
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        MockServerWebExchange exchange = exchange("/platform/tenants/1001", token(claimValues()),
                "hotel-platform");
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = current -> {
            forwarded.set(current);
            return Mono.empty();
        };

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties,
                auditProvider).filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        assertNotNull(forwarded.get().getRequest().getHeaders()
                .getFirst(SecurityConstants.HOTEL_CONTEXT));
    }

    @Test
    void platformWithoutPermissionAuditsAndRejects()
    {
        LoginUser loginUser = tenantLoginUser();
        loginUser.setPermissions(Set.of("system:user:list"));
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        MockServerWebExchange exchange = exchange("/platform/tenants/1001", token(claimValues()),
                "hotel-platform");

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties,
                auditProvider).filter(exchange, mockChain()).block();

        assertEquals(403, bodyCode(exchange));
        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient).record(captor.capture());
        AuditEvent event = captor.getValue();
        assertEquals(7L, event.getOperatorId());
        assertEquals("ACCESS_DENIED", event.getBusinessType());
        assertEquals("DENIED", event.getResultStatus());
        assertNotNull(event.getDetail().get("requiredPermission"));
    }

    @Test
    void platformAuditFailureReturns503()
    {
        LoginUser loginUser = tenantLoginUser();
        loginUser.setPermissions(Set.of("system:user:list"));
        when(redisService.hasKey(anyString())).thenReturn(true);
        when(redisService.getCacheObject(anyString())).thenReturn(loginUser);
        doThrow(new IllegalStateException("audit down")).when(auditClient).record(any(AuditEvent.class));
        MockServerWebExchange exchange = exchange("/platform/tenants/1001", token(claimValues()),
                "hotel-platform");

        new AuthFilter(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties,
                auditProvider).filter(exchange, mockChain()).block();

        assertEquals(503, bodyCode(exchange));
    }

    private LoginUser tenantLoginUser()
    {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserid(7L);
        loginUser.setUsername("alice");
        loginUser.setTenantId(10L);
        loginUser.setMembershipId(20L);
        loginUser.setTenantVersion(3L);
        loginUser.setMembershipVersion(4L);
        loginUser.setTenantName("示例酒店集团");
        loginUser.setScopeType("ALL_MERCHANT");
        loginUser.setScopeMerchantIds(Set.of(101L));
        loginUser.setScopeStoreIds(Set.of());
        return loginUser;
    }

    private Map<String, Object> claimValues()
    {
        Map<String, Object> values = new HashMap<>();
        values.put(SecurityConstants.USER_KEY, "uk");
        values.put(SecurityConstants.DETAILS_USER_ID, 7L);
        values.put(SecurityConstants.DETAILS_USERNAME, "alice");
        values.put(SecurityConstants.TENANT_ID, 10L);
        values.put(SecurityConstants.MEMBERSHIP_ID, 20L);
        values.put(SecurityConstants.TENANT_VERSION, 3L);
        values.put(SecurityConstants.MEMBERSHIP_VERSION, 4L);
        return values;
    }

    private String token(Map<String, Object> values)
    {
        return JwtUtils.createToken(values);
    }

    private MockServerWebExchange exchange(String path, String token, String audienceService)
    {
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get(path)
                .header("X-Hotel-Context", "forged")
                .header("X-Tenant-Id", "99")
                .header(SecurityConstants.FROM_SOURCE, "inner");
        if (token != null)
        {
            builder.header(SecurityConstants.AUTHORIZATION_HEADER, "Bearer " + token);
        }
        MockServerWebExchange exchange = MockServerWebExchange.from(builder.build());
        if (audienceService != null)
        {
            Route route = Route.async().id(audienceService).uri(URI.create("lb://" + audienceService))
                    .predicate(current -> true).build();
            exchange.getAttributes().put(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR, route);
        }
        return exchange;
    }

    private GatewayFilterChain mockChain()
    {
        return current -> Mono.empty();
    }

    private int bodyCode(ServerWebExchange exchange)
    {
        String body = ((MockServerHttpResponse) exchange.getResponse()).getBodyAsString().block();
        assertNotNull(body);
        return JSON.parseObject(body).getIntValue("code");
    }
}

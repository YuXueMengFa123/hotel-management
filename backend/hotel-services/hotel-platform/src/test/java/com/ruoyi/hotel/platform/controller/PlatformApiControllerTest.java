package com.ruoyi.hotel.platform.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.service.PageResult;
import com.ruoyi.hotel.platform.service.PlatformAuditService;
import com.ruoyi.hotel.platform.service.PlatformCityService;
import com.ruoyi.hotel.platform.service.PlatformCityView;
import com.ruoyi.hotel.platform.service.PlatformConfigService;
import com.ruoyi.hotel.platform.service.PlatformConfigView;
import com.ruoyi.hotel.platform.service.PlatformRequestSupport;

class PlatformApiControllerTest
{
    private PlatformConfigService configService;
    private PlatformCityService cityService;
    private PlatformAuditService auditService;
    private HotelContextSigner signer;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() throws Exception
    {
        configService = mock(PlatformConfigService.class);
        cityService = mock(PlatformCityService.class);
        auditService = mock(PlatformAuditService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        signer = new HotelContextSigner("ruoyi-gateway", "gw-1", keyPair.getPrivate());
        HotelContextVerifier verifier = new HotelContextVerifier(new HotelContextKeyRegistry(List.of(
                new HotelContextKey("gw-1", "ruoyi-gateway", keyPair.getPublic()))));
        PlatformRequestSupport support = new PlatformRequestSupport(verifier, auditService);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new PlatformConfigController(support, configService),
                new PlatformCityController(support, cityService),
                new InternalCityController(support, cityService)).build();
    }

    @Test
    void configListAndSensitiveLookupUseWrappedError() throws Exception
    {
        when(configService.list()).thenReturn(List.of(
                new PlatformConfigView("hotel.name", "示例酒店", "STRING", "名称", 1L, "2026-12-31T00:00:00Z")));
        when(configService.get("booking.secretKey")).thenThrow(
                new com.ruoyi.hotel.platform.service.PlatformApiException(404, "RESOURCE_NOT_FOUND", "配置项不存在"));

        mockMvc.perform(get("/platform/configs").header(SecurityConstants.HOTEL_CONTEXT,
                token("platform:config:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].configKey").value("hotel.name"));
        mockMvc.perform(get("/platform/configs/booking.secretKey").header(SecurityConstants.HOTEL_CONTEXT,
                token("platform:config:read")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.data.errorCode").value("RESOURCE_NOT_FOUND"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
    }

    @Test
    void configUpdateRequiresPermissionAndRejectsInvalidBody() throws Exception
    {
        mockMvc.perform(put("/platform/configs/hotel.name")
                .header(SecurityConstants.HOTEL_CONTEXT, token("platform:config:read"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"configValue\":\"新名称\",\"version\":1}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data.errorCode").value("PERMISSION_DENIED"));

        when(configService.update(eq("hotel.name"), any(), any())).thenThrow(
                new com.ruoyi.hotel.platform.service.PlatformApiException(409, "VERSION_CONFLICT", "版本冲突"));
        mockMvc.perform(put("/platform/configs/hotel.name")
                .header(SecurityConstants.HOTEL_CONTEXT, token("platform:config:update"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"configValue\":\"新名称\",\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.data.errorCode").value("VERSION_CONFLICT"));
    }

    @Test
    void cityListCreateAndStatusRoutesReturnWrappedViews() throws Exception
    {
        PlatformCityView city = new PlatformCityView(5L, "SH", "上海市", null, 1, "ACTIVE", 1L);
        when(cityService.list(null, null, null, null)).thenReturn(new PageResult<>(List.of(city), 1L, 1, 20));
        when(cityService.create(any(), any())).thenReturn(city);
        when(cityService.updateStatus(any(), any(), any())).thenReturn(
                new PlatformCityView(5L, "SH", "上海市", null, 1, "DISABLED", 2L));

        mockMvc.perform(get("/platform/cities").header(SecurityConstants.HOTEL_CONTEXT, token("platform:city:read")))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].cityCode").value("SH"));
        mockMvc.perform(post("/platform/cities").header(SecurityConstants.HOTEL_CONTEXT, token("platform:city:create"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cityCode\":\"SH\",\"cityName\":\"上海市\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").value(5));
        mockMvc.perform(post("/platform/cities/5/status")
                .header(SecurityConstants.HOTEL_CONTEXT, token("platform:city:status"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DISABLED\",\"version\":2}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value("DISABLED"));
        verify(cityService, org.mockito.Mockito.times(1)).updateStatus(eq(5L), any(), any());
    }

    @Test
    void nonPlatformContextAndMissingPermissionAreDenied() throws Exception
    {
        mockMvc.perform(get("/platform/cities").header(SecurityConstants.HOTEL_CONTEXT, token("platform:city:read")))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/platform/cities").header(SecurityConstants.HOTEL_CONTEXT, "bad"))
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.data.errorCode").value("UNAUTHENTICATED"));

        String userToken = signer.sign(base().principalType(PrincipalType.USER).tenantId(1L).membershipId(2L)
                .userId(3L).traceId("trace-user").permissions(Set.of("platform:city:read")).build());
        mockMvc.perform(get("/platform/cities").header(SecurityConstants.HOTEL_CONTEXT, userToken))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data.errorCode").value("PERMISSION_DENIED"));
        verify(auditService).recordAccessDenied(eq(1L), eq(3L), any(), eq("GET"), eq("/platform/cities"),
                eq("platform:city:read"), eq("PERMISSION_DENIED"), any());
    }

    @Test
    void internalCityEndpointAcceptsOnlyServiceContext() throws Exception
    {
        when(cityService.getInternal("SH"))
                .thenReturn(new com.ruoyi.hotel.platform.service.CityInternalView("SH", "上海市", "ACTIVE"));
        String serviceToken = signer.sign(base().principalType(PrincipalType.SERVICE).traceId("trace-service").build());

        mockMvc.perform(get("/internal/cities/SH").header(SecurityConstants.HOTEL_CONTEXT, serviceToken))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.cityCode").value("SH"));
        mockMvc.perform(get("/internal/cities/SH").header(SecurityConstants.HOTEL_CONTEXT,
                token("platform:city:read")))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data.errorCode").value("PERMISSION_DENIED"));
    }

    private String token(String... permissions)
    {
        return signer.sign(base().principalType(PrincipalType.PLATFORM).userId(9001L).traceId("trace-mvc")
                .permissions(Set.of(permissions)).build());
    }

    private HotelContextClaims.Builder base()
    {
        long now = Instant.now().getEpochSecond();
        return HotelContextClaims.builder().version(1).issuer("ruoyi-gateway").audience("hotel-platform")
                .origin("gateway").issuedAt(now - 10).expiresAt(now + 600);
    }
}

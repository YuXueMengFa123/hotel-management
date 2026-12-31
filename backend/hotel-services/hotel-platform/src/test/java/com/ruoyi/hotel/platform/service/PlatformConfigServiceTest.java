package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.repository.PlatformConfigRepository;

@ExtendWith(MockitoExtension.class)
class PlatformConfigServiceTest
{
    @Mock
    private PlatformConfigRepository repository;

    @Mock
    private PlatformAuditService auditService;

    private PlatformConfigService service;
    private HotelContextClaims claims;

    @BeforeEach
    void setUp()
    {
        service = new PlatformConfigService(repository, auditService);
        claims = HotelContextClaims.builder().version(1).issuer("ruoyi-gateway").audience("hotel-platform")
                .principalType(PrincipalType.PLATFORM).userId(9001L).traceId("trace-config")
                .permissions(Set.of("platform:config:update")).issuedAt(100).expiresAt(200).build();
    }

    @Test
    void listOnlyReturnsWhitelistedNonSensitiveKeys()
    {
        when(repository.findAll()).thenReturn(List.of(
                new PlatformConfigView("hotel.name", "示例酒店", "STRING", "名称", 1L, "2026-12-31T00:00:00Z"),
                new PlatformConfigView("booking.secretKey", "must-not-leak", "STRING", "密钥", 1L, null),
                new PlatformConfigView("unknown.key", "ignored", "STRING", "未批准", 1L, null)));

        List<PlatformConfigView> result = service.list();

        assertEquals(1, result.size());
        assertEquals("hotel.name", result.get(0).configKey());
    }

    @Test
    void sensitiveKeyIsNeverReadFromDatabase()
    {
        PlatformApiException error = assertThrows(PlatformApiException.class, () -> service.get("booking.secretKey"));

        assertEquals(404, error.status());
        assertEquals("RESOURCE_NOT_FOUND", error.errorCode());
        verify(repository, never()).findByKey(any());
    }

    @Test
    void updateRejectsSensitiveAndNonWhitelistedBeforeDatabase()
    {
        PlatformApiException sensitive = assertThrows(PlatformApiException.class,
                () -> service.update("booking.secretKey", new PlatformConfigUpdateRequest("x", 0L, null), claims));
        PlatformApiException unknown = assertThrows(PlatformApiException.class,
                () -> service.update("unknown.setting", new PlatformConfigUpdateRequest("x", 0L, null), claims));

        assertEquals("SENSITIVE_CONFIG_FORBIDDEN", sensitive.errorCode());
        assertEquals(400, sensitive.status());
        assertEquals("VALIDATION_FAILED", unknown.errorCode());
        verify(repository, never()).findByKey(any());
    }

    @Test
    void updateValidatesValueByStoredTypeWithoutUpdatingDatabase()
    {
        when(repository.findByKey("booking.advanceDays")).thenReturn(Optional.of(
                new PlatformConfigView("booking.advanceDays", "30", "INT", "提前预订天数", 2L, null)));
        when(repository.findByKey("booking.rules")).thenReturn(Optional.of(
                new PlatformConfigView("booking.rules", "{}", "JSON", "规则", 2L, null)));

        PlatformApiException json = assertThrows(PlatformApiException.class,
                () -> service.update("booking.rules", new PlatformConfigUpdateRequest("{} {}", 2L, null), claims));
        PlatformApiException integer = assertThrows(PlatformApiException.class,
                () -> service.update("booking.advanceDays", new PlatformConfigUpdateRequest("abc", 2L, null), claims));

        assertEquals("VALIDATION_FAILED", integer.errorCode());
        assertEquals("VALIDATION_FAILED", json.errorCode());
        verify(repository, never()).updateValue(any(), any(), anyLong());
    }

    @Test
    void staleVersionReturnsConflictWithCurrentVersion()
    {
        PlatformConfigView current = new PlatformConfigView("hotel.name", "旧名称", "STRING", "名称", 3L, null);
        PlatformConfigView latest = new PlatformConfigView("hotel.name", "新名称", "STRING", "名称", 4L, null);
        when(repository.findByKey("hotel.name")).thenReturn(Optional.of(current), Optional.of(latest));
        when(repository.updateValue("hotel.name", "尝试名称", 3L)).thenReturn(0);

        PlatformApiException error = assertThrows(PlatformApiException.class,
                () -> service.update("hotel.name", new PlatformConfigUpdateRequest("尝试名称", 3L, "改名"), claims));

        assertEquals(409, error.status());
        assertEquals("VERSION_CONFLICT", error.errorCode());
        assertEquals(4L, error.details().get("currentVersion"));
        verify(auditService, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void successfulUpdateWritesAuditWithoutConfigValue()
    {
        PlatformConfigView current = new PlatformConfigView("hotel.name", "旧名称", "STRING", "名称", 3L, null);
        PlatformConfigView saved = new PlatformConfigView("hotel.name", "示例酒店", "STRING", "名称", 4L,
                "2026-12-31T00:00:00Z");
        when(repository.findByKey("hotel.name")).thenReturn(Optional.of(current), Optional.of(saved));
        when(repository.updateValue("hotel.name", "示例酒店", 3L)).thenReturn(1);

        PlatformConfigView result = service.update("hotel.name",
                new PlatformConfigUpdateRequest("示例酒店", 3L, "统一名称"), claims);

        assertEquals(4L, result.version());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detail = ArgumentCaptor.forClass(Map.class);
        verify(auditService).record(eq(0L), eq(9001L), eq("USER"), eq("PLATFORM_CONFIG_UPDATED"), eq("UPDATE"),
                eq("hotel.name"), eq("SUCCESS"), eq("trace-config"), detail.capture());
        assertEquals(List.of("configValue"), detail.getValue().get("changedFields"));
        assertEquals(3L, detail.getValue().get("previousVersion"));
        assertFalse(detail.getValue().containsKey("configValue"));
        assertTrue(!detail.getValue().toString().contains("示例酒店"));
    }
}

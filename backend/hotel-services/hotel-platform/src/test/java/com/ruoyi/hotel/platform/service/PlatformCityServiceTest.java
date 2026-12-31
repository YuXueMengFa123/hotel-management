package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.platform.repository.PlatformCityRepository;
import com.ruoyi.hotel.platform.repository.PlatformCityRow;

@ExtendWith(MockitoExtension.class)
class PlatformCityServiceTest
{
    @Mock
    private PlatformCityRepository repository;

    @Mock
    private PlatformAuditService auditService;

    @Mock
    private PlatformIdGenerator idGenerator;

    private PlatformCityService service;
    private HotelContextClaims claims;

    @BeforeEach
    void setUp()
    {
        service = new PlatformCityService(repository, auditService, idGenerator);
        claims = HotelContextClaims.builder().version(1).issuer("ruoyi-gateway").audience("hotel-platform")
                .principalType(PrincipalType.PLATFORM).userId(9001L).traceId("trace-city")
                .permissions(Set.of("platform:city:create")).issuedAt(100).expiresAt(200).build();
    }

    @Test
    void createProvinceStartsActiveWithVersionZeroAndAudit()
    {
        when(repository.existsByCode("BJ")).thenReturn(false);
        when(idGenerator.nextId()).thenReturn(1001L);
        PlatformCityRow saved = new PlatformCityRow(1001L, 0L, null, "BJ", "北京市", 1, 10, 1, 0L,
                "2026-12-31T00:00:00Z");
        when(repository.findRowById(1001L)).thenReturn(saved);

        PlatformCityView result = service.create(new PlatformCityCreateRequest("BJ", " 北京市 ", null, 10), claims);

        assertEquals(1001L, result.id());
        assertEquals("BJ", result.cityCode());
        assertEquals("北京市", result.cityName());
        assertEquals("ACTIVE", result.status());
        assertEquals(0L, result.version());
        assertNull(result.provinceCode());
        verify(auditService).record(eq(0L), eq(9001L), eq("USER"), eq("CITY_CREATED"), eq("CREATE"), eq("1001"),
                eq("SUCCESS"), eq("trace-city"), any());
    }

    @Test
    void createRejectsDuplicateCodeAndInvalidRequest()
    {
        when(repository.existsByCode("BJ")).thenReturn(true);
        PlatformApiException duplicate = assertThrows(PlatformApiException.class,
                () -> service.create(new PlatformCityCreateRequest("BJ", "北京市", null, null), claims));
        PlatformApiException code = assertThrows(PlatformApiException.class,
                () -> service.create(new PlatformCityCreateRequest("bj!", "北京市", null, null), claims));
        PlatformApiException name = assertThrows(PlatformApiException.class,
                () -> service.create(new PlatformCityCreateRequest("SH", " ", null, null), claims));

        assertEquals(409, duplicate.status());
        assertEquals("DUPLICATE_CITY_CODE", duplicate.errorCode());
        assertEquals("VALIDATION_FAILED", code.errorCode());
        assertEquals("VALIDATION_FAILED", name.errorCode());
        verify(repository, never()).insert(any());
    }

    @Test
    void createChildCityResolvesProvinceCodeFromProvinceCity()
    {
        when(repository.findRowByCode("ZJ")).thenReturn(
                new PlatformCityRow(1L, 0L, null, "ZJ", "浙江省", 1, 1, 1, 0L, null));
        when(repository.existsByCode("HZ")).thenReturn(false);
        when(idGenerator.nextId()).thenReturn(1002L);
        PlatformCityRow saved = new PlatformCityRow(1002L, 1L, "ZJ", "HZ", "杭州市", 2, 2, 1, 0L, null);
        when(repository.findRowById(1002L)).thenReturn(saved);

        PlatformCityView result = service.create(new PlatformCityCreateRequest("HZ", "杭州市", "ZJ", 2), claims);

        assertEquals("ZJ", result.provinceCode());
        ArgumentCaptor<PlatformCityRow> row = ArgumentCaptor.forClass(PlatformCityRow.class);
        verify(repository).insert(row.capture());
        assertEquals(1L, row.getValue().parentId());
        assertEquals(2, row.getValue().cityLevel());
        assertEquals(2, row.getValue().sortNo());
    }

    @Test
    void updateRejectsImmutableCodeAndConflictingVersion()
    {
        PlatformCityRow existing = new PlatformCityRow(5L, 0L, null, "SH", "上海", 1, 1, 1, 3L, null);
        when(repository.findRowById(5L)).thenReturn(existing);

        PlatformApiException immutable = assertThrows(PlatformApiException.class,
                () -> service.update(5L, new PlatformCityUpdateRequest("SH2", "上海", null, 1, 3L), claims));

        assertEquals(409, immutable.status());
        assertEquals("CITY_CODE_IMMUTABLE", immutable.errorCode());
        verify(repository, never()).update(anyLong(), any(), anyLong(), anyInt(), anyInt(), anyLong());

        when(repository.update(eq(5L), eq("上海市"), eq(0L), eq(1), eq(2), eq(3L))).thenReturn(0);
        PlatformApiException conflict = assertThrows(PlatformApiException.class,
                () -> service.update(5L, new PlatformCityUpdateRequest("SH", "上海市", null, 2, 3L), claims));
        assertEquals("VERSION_CONFLICT", conflict.errorCode());
        assertEquals(3L, conflict.details().get("currentVersion"));
        verify(auditService, never()).record(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateWritesChangedFieldsOnlyToAudit()
    {
        PlatformCityRow existing = new PlatformCityRow(5L, 0L, null, "SH", "上海", 1, 1, 1, 2L, null);
        PlatformCityRow saved = new PlatformCityRow(5L, 0L, null, "SH", "上海市", 1, 2, 1, 3L,
                "2026-12-31T00:00:00Z");
        when(repository.findRowById(5L)).thenReturn(existing, saved);
        when(repository.update(5L, "上海市", 0L, 1, 2, 2L)).thenReturn(1);

        PlatformCityView result = service.update(5L,
                new PlatformCityUpdateRequest("SH", "上海市", null, 2, 2L), claims);

        assertEquals(3L, result.version());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> detail = ArgumentCaptor.forClass(Map.class);
        verify(auditService).record(eq(0L), eq(9001L), eq("USER"), eq("CITY_UPDATED"), eq("UPDATE"), eq("5"),
                eq("SUCCESS"), eq("trace-city"), detail.capture());
        assertEquals(List.of("cityName", "sort"), detail.getValue().get("changedFields"));
        assertEquals(2L, detail.getValue().get("previousVersion"));
        assertEquals(3L, detail.getValue().get("version"));
    }

    @Test
    void statusChangeUsesCasAndRejectsInvalidTransition()
    {
        PlatformCityRow active = new PlatformCityRow(5L, 0L, null, "SH", "上海", 1, 1, 1, 1L, null);
        PlatformCityRow disabled = new PlatformCityRow(5L, 0L, null, "SH", "上海", 1, 1, 0, 2L,
                "2026-12-31T00:00:00Z");
        when(repository.findRowById(5L)).thenReturn(active, disabled);
        when(repository.updateStatus(5L, 0, 1L)).thenReturn(1);

        PlatformCityView result = service.updateStatus(5L, new CityStatusRequest("DISABLED", 1L, "停用"), claims);

        assertEquals("DISABLED", result.status());
        assertEquals(2L, result.version());
        verify(auditService).record(eq(0L), eq(9001L), eq("USER"), eq("CITY_STATUS_CHANGED"), eq("STATUS_CHANGE"),
                eq("5"), eq("SUCCESS"), eq("trace-city"), any());

        when(repository.findRowById(5L)).thenReturn(disabled);
        PlatformApiException same = assertThrows(PlatformApiException.class,
                () -> service.updateStatus(5L, new CityStatusRequest("DISABLED", 2L, null), claims));
        PlatformApiException invalid = assertThrows(PlatformApiException.class,
                () -> service.updateStatus(5L, new CityStatusRequest("ARCHIVED", 2L, null), claims));
        assertEquals("INVALID_STATE_TRANSITION", same.errorCode());
        assertEquals("VALIDATION_FAILED", invalid.errorCode());
    }

    @Test
    void listNormalizesAndCapsPaging()
    {
        when(repository.search(null, "ACTIVE", 1, 100)).thenReturn(new PageResult<>(List.of(), 0L, 1, 100));

        PageResult<PlatformCityView> result = service.list(" ", " active ", 1, 1000);

        assertEquals(100, result.pageSize());
        PlatformApiException badPage = assertThrows(PlatformApiException.class, () -> service.list(null, null, 0, 20));
        PlatformApiException badStatus = assertThrows(PlatformApiException.class,
                () -> service.list(null, "ARCHIVED", 1, 20));
        assertEquals("VALIDATION_FAILED", badPage.errorCode());
        assertEquals("VALIDATION_FAILED", badStatus.errorCode());
    }

    private static int anyInt()
    {
        return org.mockito.ArgumentMatchers.anyInt();
    }
}

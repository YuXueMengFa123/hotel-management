package com.ruoyi.hotel.platform.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.hotel.platform.repository.PlatformCityRepository;
import com.ruoyi.hotel.platform.repository.PlatformCityRow;

/**
 * 平台城市基础数据服务。城市编码不可变，状态与内容均使用 version 乐观锁。
 */
@Service
public class PlatformCityService
{
    private static final String CODE_PATTERN = "^[A-Z0-9]{2,20}$";
    private final PlatformCityRepository repository;
    private final PlatformAuditService auditService;
    private final PlatformIdGenerator idGenerator;

    public PlatformCityService(PlatformCityRepository repository, PlatformAuditService auditService,
            PlatformIdGenerator idGenerator)
    {
        this.repository = repository;
        this.auditService = auditService;
        this.idGenerator = idGenerator;
    }

    public PageResult<PlatformCityView> list(String keyword, String status, Integer pageNum, Integer pageSize)
    {
        int page = pageNum == null ? 1 : pageNum;
        int size = pageSize == null ? 20 : pageSize;
        if (page < 1)
        {
            throw validation("pageNum 必须大于等于 1", "pageNum");
        }
        if (size < 1)
        {
            throw validation("pageSize 必须大于等于 1", "pageSize");
        }
        if (size > 100)
        {
            size = 100;
        }
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String normalizedStatus = null;
        if (status != null && !status.isBlank())
        {
            normalizedStatus = status.trim().toUpperCase(Locale.ROOT);
            if (!"ACTIVE".equals(normalizedStatus) && !"DISABLED".equals(normalizedStatus))
            {
                throw validation("status 只能是 ACTIVE 或 DISABLED", "status");
            }
        }
        return repository.search(normalizedKeyword, normalizedStatus, page, size);
    }

    public CityInternalView getInternal(String cityCode)
    {
        PlatformCityRow row = repository.findRowByCode(cityCode == null ? null : cityCode.trim());
        if (row == null)
        {
            throw new PlatformApiException(404, "RESOURCE_NOT_FOUND", "城市不存在");
        }
        return new CityInternalView(row.cityCode(), row.cityName(), statusName(row.status()));
    }

    @Transactional
    public PlatformCityView create(PlatformCityCreateRequest request, HotelContextClaims claims)
    {
        if (request == null)
        {
            throw validation("请求体不能为空", "body");
        }
        String cityCode = requireCode(request.cityCode(), "cityCode");
        String cityName = requireCityName(request.cityName());
        String provinceCode = normalizeProvinceCode(request.provinceCode());
        int sort = validateSort(request.sort() == null ? 0 : request.sort());
        if (repository.existsByCode(cityCode))
        {
            throw duplicateCode(cityCode);
        }
        PlatformCityRow parent = provinceCode == null ? null : resolveProvince(provinceCode);
        long id = idGenerator.nextId();
        long parentId = parent == null ? 0L : parent.id();
        int cityLevel = parent == null ? 1 : 2;
        PlatformCityRow row = new PlatformCityRow(id, parentId, provinceCode, cityCode, cityName, cityLevel, sort, 1,
                0L, null);
        try
        {
            repository.insert(row);
        }
        catch (DuplicateKeyException e)
        {
            throw duplicateCode(cityCode);
        }
        PlatformCityRow saved = repository.findRowById(id);
        if (saved == null)
        {
            saved = row;
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("cityCode", cityCode);
        detail.put("status", "ACTIVE");
        detail.put("version", 0L);
        auditService.record(0L, claims.userId(), "USER", "CITY_CREATED", "CREATE", String.valueOf(id), "SUCCESS",
                claims.traceId(), detail);
        return toView(saved);
    }

    @Transactional
    public PlatformCityView update(Long cityId, PlatformCityUpdateRequest request, HotelContextClaims claims)
    {
        if (request == null)
        {
            throw validation("请求体不能为空", "body");
        }
        requireVersion(request.version());
        PlatformCityRow existing = repository.findRowById(cityId);
        if (existing == null)
        {
            throw notFound();
        }
        if (request.cityCode() != null && !existing.cityCode().equals(request.cityCode().trim()))
        {
            throw new PlatformApiException(409, "CITY_CODE_IMMUTABLE", "城市编码不可修改",
                    Map.of("cityCode", existing.cityCode()));
        }
        String cityName = requireCityName(request.cityName());
        int sort = request.sort() == null ? existing.sortNo() : validateSort(request.sort());
        long parentId = existing.parentId();
        int cityLevel = existing.cityLevel();
        String provinceCode = existing.provinceCode();
        if (request.provinceCode() != null && !request.provinceCode().isBlank())
        {
            String requestedProvince = normalizeProvinceCode(request.provinceCode());
            PlatformCityRow parent = resolveProvince(requestedProvince);
            if (parent.id() == existing.id())
            {
                throw validation("省份不能引用城市自身", "provinceCode");
            }
            if (repository.hasChildren(existing.id()))
            {
                throw validation("存在下级城市的省份不能调整为地市", "provinceCode");
            }
            parentId = parent.id();
            cityLevel = 2;
            provinceCode = parent.cityCode();
        }
        int updated = repository.update(cityId, cityName, parentId, cityLevel, sort, request.version());
        if (updated == 0)
        {
            PlatformCityRow latest = repository.findRowById(cityId);
            if (latest == null)
            {
                throw notFound();
            }
            throw conflict(latest.version());
        }
        PlatformCityRow saved = repository.findRowById(cityId);
        if (saved == null)
        {
            saved = new PlatformCityRow(cityId, parentId, provinceCode, existing.cityCode(), cityName, cityLevel, sort,
                    existing.status(), existing.version() + 1, existing.updateTime());
        }
        List<String> changedFields = new ArrayList<>();
        if (!existing.cityName().equals(cityName))
        {
            changedFields.add("cityName");
        }
        if (existing.parentId() != parentId)
        {
            changedFields.add("provinceCode");
        }
        if (existing.sortNo() != sort)
        {
            changedFields.add("sort");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("cityCode", saved.cityCode());
        detail.put("previousVersion", existing.version());
        detail.put("version", saved.version());
        detail.put("changedFields", List.copyOf(changedFields));
        auditService.record(0L, claims.userId(), "USER", "CITY_UPDATED", "UPDATE", String.valueOf(cityId), "SUCCESS",
                claims.traceId(), detail);
        return toView(saved);
    }

    @Transactional
    public PlatformCityView updateStatus(Long cityId, CityStatusRequest request, HotelContextClaims claims)
    {
        if (request == null)
        {
            throw validation("请求体不能为空", "body");
        }
        requireVersion(request.version());
        if (request.reason() != null && request.reason().length() > 500)
        {
            throw validation("reason 长度不能超过 500 字符", "reason");
        }
        String target = request.status() == null ? "" : request.status().trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVE".equals(target) && !"DISABLED".equals(target))
        {
            throw validation("status 只能是 ACTIVE 或 DISABLED", "status");
        }
        PlatformCityRow existing = repository.findRowById(cityId);
        if (existing == null)
        {
            throw notFound();
        }
        String previousStatus = statusName(existing.status());
        if (previousStatus.equals(target))
        {
            throw new PlatformApiException(409, "INVALID_STATE_TRANSITION", "城市已处于目标状态",
                    Map.of("currentStatus", previousStatus));
        }
        int statusValue = "ACTIVE".equals(target) ? 1 : 0;
        int updated = repository.updateStatus(cityId, statusValue, request.version());
        if (updated == 0)
        {
            PlatformCityRow latest = repository.findRowById(cityId);
            if (latest == null)
            {
                throw notFound();
            }
            throw conflict(latest.version());
        }
        PlatformCityRow saved = repository.findRowById(cityId);
        if (saved == null)
        {
            saved = new PlatformCityRow(cityId, existing.parentId(), existing.provinceCode(), existing.cityCode(),
                    existing.cityName(), existing.cityLevel(), existing.sortNo(), statusValue,
                    existing.version() + 1, existing.updateTime());
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("cityCode", saved.cityCode());
        detail.put("previousStatus", previousStatus);
        detail.put("status", target);
        detail.put("previousVersion", existing.version());
        detail.put("version", saved.version());
        auditService.record(0L, claims.userId(), "USER", "CITY_STATUS_CHANGED", "STATUS_CHANGE",
                String.valueOf(cityId), "SUCCESS", claims.traceId(), detail);
        return toView(saved);
    }

    private PlatformCityRow resolveProvince(String provinceCode)
    {
        PlatformCityRow parent = repository.findRowByCode(provinceCode);
        if (parent == null || parent.cityLevel() != 1 || parent.parentId() != 0L)
        {
            throw validation("provinceCode 必须指向存在的省级城市", "provinceCode");
        }
        return parent;
    }

    private String requireCode(String value, String field)
    {
        String code = value == null ? "" : value.trim();
        if (!code.matches(CODE_PATTERN))
        {
            throw validation("cityCode 必须为 2-20 位大写字母或数字", field);
        }
        return code;
    }

    private String normalizeProvinceCode(String value)
    {
        if (value == null || value.isBlank())
        {
            return null;
        }
        String code = value.trim();
        if (!code.matches(CODE_PATTERN))
        {
            throw validation("provinceCode 必须为 2-20 位大写字母或数字", "provinceCode");
        }
        return code;
    }

    private String requireCityName(String value)
    {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 64)
        {
            throw validation("cityName 不能为空且长度不能超过 64 字符", "cityName");
        }
        return name;
    }

    private int validateSort(int sort)
    {
        if (sort < 0)
        {
            throw validation("sort 必须为非负整数", "sort");
        }
        return sort;
    }

    private long requireVersion(Long version)
    {
        if (version == null || version < 0)
        {
            throw validation("version 必须为非负整数", "version");
        }
        return version;
    }

    private PlatformApiException duplicateCode(String cityCode)
    {
        return new PlatformApiException(409, "DUPLICATE_CITY_CODE", "城市编码已存在", Map.of("cityCode", cityCode));
    }

    private PlatformApiException notFound()
    {
        return new PlatformApiException(404, "RESOURCE_NOT_FOUND", "城市不存在");
    }

    private PlatformApiException conflict(long currentVersion)
    {
        return new PlatformApiException(409, "VERSION_CONFLICT", "城市版本已变化，请刷新后重试",
                Map.of("currentVersion", currentVersion));
    }

    private PlatformApiException validation(String message, String field)
    {
        return new PlatformApiException(400, "VALIDATION_FAILED", message, Map.of("field", field));
    }

    private static String statusName(int status)
    {
        return status == 1 ? "ACTIVE" : "DISABLED";
    }

    private static PlatformCityView toView(PlatformCityRow row)
    {
        return new PlatformCityView(row.id(), row.cityCode(), row.cityName(), row.provinceCode(), row.sortNo(),
                statusName(row.status()), row.version());
    }
}

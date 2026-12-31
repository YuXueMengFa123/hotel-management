package com.ruoyi.hotel.platform.service;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.hotel.platform.repository.PlatformConfigRepository;

/**
 * 平台配置读写。只暴露白名单非敏感键，值校验失败时不落库、不泄露配置值到审计和日志。
 */
@Service
public class PlatformConfigService
{
    private static final int MAX_VALUE_LENGTH = 16000;
    private final PlatformConfigRepository repository;
    private final PlatformAuditService auditService;
    private final ObjectMapper strictMapper;

    public PlatformConfigService(PlatformConfigRepository repository, PlatformAuditService auditService)
    {
        this.repository = repository;
        this.auditService = auditService;
        this.strictMapper = new ObjectMapper();
        this.strictMapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    public List<PlatformConfigView> list()
    {
        return repository.findAll().stream()
                .filter(view -> PlatformConfigCatalog.isWhitelisted(view.configKey())
                        && !PlatformConfigCatalog.isSensitive(view.configKey()))
                .toList();
    }

    public PlatformConfigView get(String configKey)
    {
        if (PlatformConfigCatalog.isSensitive(configKey))
        {
            throw notFound();
        }
        if (!PlatformConfigCatalog.isWhitelisted(configKey))
        {
            throw new PlatformApiException(404, "RESOURCE_NOT_FOUND", "配置项不存在");
        }
        return repository.findByKey(configKey).orElseThrow(this::notFound);
    }

    @Transactional
    public PlatformConfigView update(String configKey, PlatformConfigUpdateRequest request, HotelContextClaims claims)
    {
        if (PlatformConfigCatalog.isSensitive(configKey))
        {
            throw new PlatformApiException(400, "SENSITIVE_CONFIG_FORBIDDEN", "敏感配置不允许通过平台配置接口读写");
        }
        if (!PlatformConfigCatalog.isWhitelisted(configKey))
        {
            throw new PlatformApiException(400, "VALIDATION_FAILED", "配置键不在白名单内",
                    Map.of("field", "configKey"));
        }
        if (request == null || request.version() == null || request.version() < 0)
        {
            throw new PlatformApiException(400, "VALIDATION_FAILED", "version 必须为非负整数",
                    Map.of("field", "version"));
        }
        if (request.reason() != null && request.reason().length() > 500)
        {
            throw new PlatformApiException(400, "VALIDATION_FAILED", "reason 长度不能超过 500 字符",
                    Map.of("field", "reason"));
        }
        PlatformConfigView current = repository.findByKey(configKey)
                .orElseThrow(() -> new PlatformApiException(404, "RESOURCE_NOT_FOUND", "配置项不存在"));
        validateValue(current.valueType(), request.configValue());
        int updated = repository.updateValue(configKey, request.configValue(), request.version());
        if (updated == 0)
        {
            PlatformConfigView latest = repository.findByKey(configKey).orElseThrow(this::notFound);
            throw conflict(latest.version());
        }
        PlatformConfigView saved = repository.findByKey(configKey).orElseThrow(this::notFound);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("configKey", configKey);
        detail.put("valueType", saved.valueType());
        detail.put("previousVersion", current.version());
        detail.put("version", saved.version());
        detail.put("changedFields", List.of("configValue"));
        auditService.record(0L, claims.userId(), "USER", "PLATFORM_CONFIG_UPDATED", "UPDATE", configKey, "SUCCESS",
                claims.traceId(), detail);
        return saved;
    }

    private void validateValue(String valueType, String value)
    {
        if (value == null)
        {
            throw invalidValue("配置值不能为空");
        }
        if (value.length() > MAX_VALUE_LENGTH)
        {
            throw invalidValue("配置值长度不能超过 " + MAX_VALUE_LENGTH + " 字符");
        }
        String type = valueType == null ? "STRING" : valueType.trim().toUpperCase(Locale.ROOT);
        switch (type)
        {
            case "STRING":
                if (value.isBlank())
                {
                    throw invalidValue("字符串配置值不能为空");
                }
                return;
            case "INT":
                if (!value.matches("[+-]?[0-9]{1,10}"))
                {
                    throw invalidValue("整数配置值格式非法");
                }
                try
                {
                    long parsed = Long.parseLong(value);
                    if (parsed < Integer.MIN_VALUE || parsed > Integer.MAX_VALUE)
                    {
                        throw invalidValue("整数配置值超出 32 位范围");
                    }
                }
                catch (NumberFormatException e)
                {
                    throw invalidValue("整数配置值格式非法");
                }
                return;
            case "BOOL":
                if (!"true".equals(value) && !"false".equals(value))
                {
                    throw invalidValue("布尔配置值只能是 true 或 false");
                }
                return;
            case "JSON":
                validateJson(value);
                return;
            case "ENUM":
                if (value.isBlank() || value.length() > 128 || !value.matches("[A-Za-z0-9_.:-]+"))
                {
                    throw invalidValue("枚举配置值格式非法");
                }
                return;
            default:
                throw invalidValue("不支持的配置值类型");
        }
    }

    private void validateJson(String value)
    {
        try (JsonParser parser = strictMapper.getFactory().createParser(value))
        {
            JsonNode node = strictMapper.readTree(parser);
            if (node == null || node.isMissingNode() || parser.nextToken() != null)
            {
                throw invalidValue("JSON 配置值格式非法");
            }
        }
        catch (IOException e)
        {
            throw invalidValue("JSON 配置值格式非法");
        }
    }

    private PlatformApiException invalidValue(String message)
    {
        return new PlatformApiException(400, "VALIDATION_FAILED", message, Map.of("field", "configValue"));
    }

    private PlatformApiException notFound()
    {
        return new PlatformApiException(404, "RESOURCE_NOT_FOUND", "配置项不存在");
    }

    private PlatformApiException conflict(long currentVersion)
    {
        return new PlatformApiException(409, "VERSION_CONFLICT", "配置项版本已变化，请刷新后重试",
                Map.of("currentVersion", currentVersion));
    }
}

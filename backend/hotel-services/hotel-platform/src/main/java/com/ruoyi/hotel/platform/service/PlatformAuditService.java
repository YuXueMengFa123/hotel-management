package com.ruoyi.hotel.platform.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.exception.ServiceException;

/**
 * 平台侧审计写入封装。写入失败直接抛出，调用方事务或 HTTP 处理必须失败关闭。
 */
@Service
public class PlatformAuditService
{
    private final HotelAuditClient auditClient;

    public PlatformAuditService(ObjectProvider<HotelAuditClient> provider)
    {
        this.auditClient = provider.getIfAvailable();
    }

    public void record(Long tenantId, Long operatorId, String operatorType, String businessType, String action,
            String businessId, String resultStatus, String requestId, Map<String, Object> detail)
    {
        if (auditClient == null)
        {
            throw new ServiceException("审计写入客户端未配置", HttpStatus.SERVICE_UNAVAILABLE);
        }
        Map<String, Object> copy = detail == null ? new LinkedHashMap<>() : new LinkedHashMap<>(detail);
        if (tenantId == null && !copy.containsKey("tenantIdReason"))
        {
            copy.put("tenantIdReason", "事件不属于单一租户或目标租户不存在");
        }
        if (operatorId == null && !copy.containsKey("operatorIdReason"))
        {
            copy.put("operatorIdReason", "调用方未携带操作者用户ID");
        }
        AuditEvent event = new AuditEvent();
        event.setTenantId(tenantId);
        event.setOperatorId(operatorId);
        event.setOperatorType(operatorType);
        event.setBusinessType(businessType);
        event.setAction(action);
        event.setBusinessId(businessId);
        event.setResultStatus(resultStatus);
        event.setRequestId(requestId);
        event.setDetail(copy);
        auditClient.record(event);
    }

    public void recordDenied(Long operatorId, String traceId, String path, String reason)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("tenantIdReason", "平台级未授权访问没有单一当前租户");
        if (operatorId == null)
        {
            detail.put("operatorIdReason", "未通过 PLATFORM 上下文校验");
        }
        detail.put("targetPath", path);
        detail.put("reason", reason);
        String requestId = traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
        record(null, operatorId, operatorId == null ? "ANONYMOUS" : "USER", "ACCESS_DENIED", "ACCESS",
                path, "DENIED", requestId, detail);
    }

    /**
     * G1-07 拒绝审计：使用调用方已认证租户（平台为 0），仅记录拒绝结果与最小上下文。
     */
    public void recordAccessDenied(Long tenantId, Long operatorId, String traceId, String method, String path,
            String requiredPermission, String errorCode, String reason)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("result", "DENIED");
        detail.put("reasonCode", errorCode);
        detail.put("method", method);
        detail.put("path", path);
        detail.put("requiredPermission", requiredPermission);
        detail.put("reason", reason);
        String requestId = traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
        record(tenantId, operatorId, operatorId == null ? "ANONYMOUS" : "USER", "ACCESS_DENIED", "ACCESS",
                path, "DENIED", requestId, detail);
    }

    /**
     * G1-07 冲突/状态拒绝审计：调用方已决定返回确定性 4xx，审计失败只由调用方告警、不改写响应。
     */
    public void recordRejected(Long tenantId, Long operatorId, String traceId, String actionType, String operation,
            String method, String path, String businessId, String errorCode)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("result", "DENIED");
        detail.put("reasonCode", errorCode);
        detail.put("method", method);
        detail.put("path", path);
        String requestId = traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
        record(tenantId, operatorId, operatorId == null ? "SYSTEM" : "USER", actionType + "_REJECTED", operation,
                businessId == null ? "0" : businessId, "DENIED", requestId, detail);
    }
}

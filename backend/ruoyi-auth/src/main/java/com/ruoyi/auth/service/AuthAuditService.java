package com.ruoyi.auth.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.utils.uuid.IdUtils;
import com.ruoyi.system.api.model.LoginUser;

/**
 * 认证侧审计写入。登录/切换成功与拒绝都在同步路径中写入；写入失败直接抛出，由调用方失败关闭。
 */
@Service
public class AuthAuditService
{
    private final HotelAuditClient auditClient;

    public AuthAuditService(HotelAuditClient auditClient)
    {
        this.auditClient = auditClient;
    }

    public void recordLoginSuccess(LoginUser user)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("username", user.getUsername());
        detail.put("membershipId", user.getMembershipId());
        if (user.getTenantId() == null)
        {
            detail.put("tenantIdReason", "登录成功但未选择租户");
        }
        record(user.getTenantId(), user.getUserid(), "USER", "AUTH_LOGIN", "LOGIN",
                user.getUserid() == null ? null : String.valueOf(user.getUserid()), "SUCCESS",
                IdUtils.fastUUID(), detail);
    }

    public void recordLoginFailure(String username, Long requestedTenantId, Long requestedMembershipId,
            String reason)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("loginName", username);
        detail.put("reason", reason);
        detail.put("requestedTenantId", requestedTenantId);
        detail.put("requestedMembershipId", requestedMembershipId);
        // 认证失败时客户端传入的 tenantId 不可信，tenant_id 必须留空并记录原因
        detail.put("tenantIdReason", "登录失败，请求中的租户选择未经认证，不作为可信 tenantId");
        record(null, null, "ANONYMOUS", "AUTH_LOGIN", "LOGIN", null, "FAILURE",
                IdUtils.fastUUID(), detail);
    }

    public void recordSwitchSuccess(Long previousTenantId, Long previousMembershipId, LoginUser target)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("previousTenantId", previousTenantId);
        detail.put("previousMembershipId", previousMembershipId);
        detail.put("targetTenantId", target.getTenantId());
        detail.put("targetMembershipId", target.getMembershipId());
        record(target.getTenantId(), target.getUserid(), "USER", "AUTH_TENANT_SWITCH", "SWITCH",
                String.valueOf(target.getTenantId()), "SUCCESS", IdUtils.fastUUID(), detail);
    }

    public void recordSwitchFailure(LoginUser current, Long targetTenantId, Long targetMembershipId,
            String reason)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("currentTenantId", current == null ? null : current.getTenantId());
        detail.put("currentMembershipId", current == null ? null : current.getMembershipId());
        detail.put("targetTenantId", targetTenantId);
        detail.put("targetMembershipId", targetMembershipId);
        detail.put("reason", reason);
        Long tenantId = current == null ? null : current.getTenantId();
        record(tenantId, current == null ? null : current.getUserid(), "USER", "AUTH_TENANT_SWITCH",
                "SWITCH", targetTenantId == null ? null : String.valueOf(targetTenantId), "REJECTED",
                IdUtils.fastUUID(), detail);
    }

    private void record(Long tenantId, Long operatorId, String operatorType, String businessType,
            String action, String businessId, String resultStatus, String requestId, Map<String, Object> detail)
    {
        Map<String, Object> copy = new LinkedHashMap<>(detail);
        if (tenantId == null && !copy.containsKey("tenantIdReason"))
        {
            copy.put("tenantIdReason", "事件没有单一可信租户");
        }
        if (operatorId == null && !copy.containsKey("operatorIdReason"))
        {
            copy.put("operatorIdReason", "登录失败/认证前无法确定操作者");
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
}

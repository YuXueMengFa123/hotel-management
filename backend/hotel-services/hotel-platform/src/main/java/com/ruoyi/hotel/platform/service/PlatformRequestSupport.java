package com.ruoyi.hotel.platform.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;

/**
 * 平台接口统一适配：上下文校验、权限码、业务错误到 R 的映射、拒绝审计与安全日志。
 */
@Component
public class PlatformRequestSupport
{
    private static final Logger log = LoggerFactory.getLogger(PlatformRequestSupport.class);
    private static final String AUDIENCE = "hotel-platform";

    private final HotelContextVerifier verifier;
    private final PlatformAuditService auditService;

    public PlatformRequestSupport(HotelContextVerifier verifier, PlatformAuditService auditService)
    {
        this.verifier = verifier;
        this.auditService = auditService;
    }

    public <T> R<T> call(String context, String method, String path, String requiredPermission, String auditAction,
            String auditOperation, Function<HotelContextClaims, T> action)
    {
        HotelContextClaims claims;
        try
        {
            claims = verifier.verify(context, AUDIENCE);
        }
        catch (HotelContextVerificationException e)
        {
            log.warn("平台接口上下文无效 method={} path={} reason={}", method, path, e.getMessage());
            return failure(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "未认证或上下文无效", Map.of());
        }
        if (claims.principalType() != PrincipalType.PLATFORM)
        {
            recordDenied(claims, method, path, requiredPermission, "仅允许平台级上下文");
            return failure(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "无平台管理权限", Map.of());
        }
        if (!claims.hasPermission(requiredPermission))
        {
            recordDenied(claims, method, path, requiredPermission, "缺少所需平台权限码");
            return failure(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "无平台管理权限",
                    Map.of("requiredPermission", requiredPermission));
        }
        try
        {
            return R.ok(action.apply(claims));
        }
        catch (PlatformApiException e)
        {
            if (auditAction != null && e.status() >= 400 && e.status() < 500)
            {
                try
                {
                    auditService.recordRejected(0L, claims.userId(), claims.traceId(), auditAction,
                            auditOperation, method, path, businessIdFrom(path), e.errorCode());
                }
                catch (RuntimeException auditError)
                {
                    log.warn("平台拒绝审计写入失败 method={} path={} errorCode={} auditError={}", method, path,
                            e.errorCode(), auditError.getClass().getSimpleName());
                }
            }
            return failure(e.status(), e.errorCode(), e.getMessage(), e.details());
        }
        catch (ServiceException e)
        {
            int status = e.getCode() == null ? HttpStatus.SERVICE_UNAVAILABLE : e.getCode();
            if (status >= 500)
            {
                log.error("平台接口依赖失败 method={} path={} status={}", method, path, status);
                return failure(status, "DEPENDENCY_UNAVAILABLE", "服务暂不可用，请稍后重试", Map.of());
            }
            return failure(status, "REQUEST_FAILED", e.getMessage() == null ? "请求失败" : e.getMessage(), Map.of());
        }
        catch (RuntimeException e)
        {
            log.error("平台接口内部错误 method={} path={} type={}", method, path, e.getClass().getSimpleName());
            return failure(HttpStatus.ERROR, "INTERNAL_ERROR", "服务内部错误", Map.of());
        }
    }

    public <T> R<T> callService(String context, String method, String path, Supplier<T> action)
    {
        HotelContextClaims claims;
        try
        {
            claims = verifier.verify(context, AUDIENCE);
        }
        catch (HotelContextVerificationException e)
        {
            log.warn("内部接口上下文无效 method={} path={} reason={}", method, path, e.getMessage());
            return failure(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "未认证或上下文无效", Map.of());
        }
        if (claims.principalType() != PrincipalType.SERVICE)
        {
            log.warn("内部接口拒绝非 SERVICE 调用 method={} path={}", method, path);
            recordDenied(claims, method, path, "SERVICE", "仅允许内部服务调用");
            return failure(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "仅允许内部服务调用", Map.of());
        }
        try
        {
            return R.ok(action.get());
        }
        catch (PlatformApiException e)
        {
            return failure(e.status(), e.errorCode(), e.getMessage(), e.details());
        }
        catch (RuntimeException e)
        {
            log.error("内部接口处理失败 method={} path={} type={}", method, path, e.getClass().getSimpleName());
            return failure(HttpStatus.ERROR, "INTERNAL_ERROR", "服务内部错误", Map.of());
        }
    }

    private void recordDenied(HotelContextClaims claims, String method, String path, String requiredPermission,
            String reason)
    {
        long tenantId = claims.tenantId() == null ? 0L : claims.tenantId();
        try
        {
            auditService.recordAccessDenied(tenantId, claims.userId(), claims.traceId(), method, path,
                    requiredPermission, "PERMISSION_DENIED", reason);
        }
        catch (RuntimeException auditError)
        {
            log.warn("平台拒绝审计写入失败 method={} path={} auditError={}", method, path,
                    auditError.getClass().getSimpleName());
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static <T> R<T> failure(int status, String errorCode, String message, Map<String, Object> details)
    {
        R<T> response = R.fail(status, message);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("errorCode", errorCode);
        data.put("details", details == null ? Map.of() : new LinkedHashMap<>(details));
        response.setData((T) (Object) data);
        return response;
    }

    private static String businessIdFrom(String path)
    {
        if (path == null)
        {
            return "0";
        }
        String normalized = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int slash = normalized.lastIndexOf('/');
        String last = slash < 0 ? normalized : normalized.substring(slash + 1);
        if ("status".equals(last) && slash > 0)
        {
            String prefix = normalized.substring(0, slash);
            int previous = prefix.lastIndexOf('/');
            last = previous < 0 ? prefix : prefix.substring(previous + 1);
        }
        return last.isBlank() ? "0" : last;
    }
}

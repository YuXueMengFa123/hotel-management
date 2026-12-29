package com.ruoyi.auth.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.auth.form.LoginBody;
import com.ruoyi.auth.form.RegisterBody;
import com.ruoyi.auth.form.TenantSwitchBody;
import com.ruoyi.auth.form.UnLockBody;
import com.ruoyi.auth.service.AuthAuditService;
import com.ruoyi.auth.service.SysLoginService;
import com.ruoyi.auth.service.TenantSessionService;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.utils.JwtUtils;
import com.ruoyi.common.core.utils.StringUtils;
import com.ruoyi.common.security.auth.AuthUtil;
import com.ruoyi.common.security.service.TokenService;
import com.ruoyi.common.security.utils.SecurityUtils;
import com.ruoyi.system.api.model.LoginUser;

/**
 * token 控制
 * 
 * @author ruoyi
 */
@RestController
public class TokenController
{
    @Autowired
    private TokenService tokenService;

    @Autowired
    private SysLoginService sysLoginService;

    @Autowired
    private TenantSessionService tenantSessionService;

    @Autowired
    private AuthAuditService authAuditService;

    @PostMapping("login")
    public R<?> login(@RequestBody LoginBody form)
    {
        // 用户登录并解析租户选择
        LoginUser userInfo = sysLoginService.login(form.getUsername(), form.getPassword(),
                form.getTenantId(), form.getMembershipId());
        // 获取登录token
        Map<String, Object> result = tokenResult(userInfo);
        try
        {
            authAuditService.recordLoginSuccess(userInfo);
        }
        catch (RuntimeException e)
        {
            // 审计失败即拒绝本次登录，不能留下已签发的会话
            tokenService.delLoginUser(String.valueOf(result.get("access_token")));
            throw e;
        }
        return R.ok(result);
    }

    /**
     * 主动切换当前租户。成功后旧 token 立即失效。
     */
    @PostMapping("tenant/switch")
    public R<?> switchTenant(@RequestBody TenantSwitchBody form, HttpServletRequest request)
    {
        LoginUser loginUser = tokenService.getLoginUser(request);
        if (StringUtils.isNull(loginUser))
        {
            return R.fail(401, "登录状态已过期");
        }
        String oldToken = SecurityUtils.getToken(request);
        Long previousTenantId = loginUser.getTenantId();
        Long previousMembershipId = loginUser.getMembershipId();
        try
        {
            tenantSessionService.switchTenant(loginUser, form.getTenantId(), form.getMembershipId());
        }
        catch (ServiceException e)
        {
            authAuditService.recordSwitchFailure(loginUser, form.getTenantId(), form.getMembershipId(),
                    e.getMessage());
            throw e;
        }
        catch (RuntimeException e)
        {
            String message = StringUtils.isBlank(e.getMessage()) ? "切换租户处理异常" : e.getMessage();
            authAuditService.recordSwitchFailure(loginUser, form.getTenantId(), form.getMembershipId(),
                    message);
            throw e;
        }
        Map<String, Object> result = tokenResult(loginUser);
        try
        {
            authAuditService.recordSwitchSuccess(previousTenantId, previousMembershipId, loginUser);
        }
        catch (RuntimeException e)
        {
            // 审计失败即拒绝本次切换，保留旧会话并撤销刚签发的令牌
            tokenService.delLoginUser(String.valueOf(result.get("access_token")));
            throw e;
        }
        if (StringUtils.isNotEmpty(oldToken))
        {
            tokenService.delLoginUser(oldToken);
        }
        return R.ok(result);
    }

    private Map<String, Object> tokenResult(LoginUser loginUser)
    {
        Map<String, Object> result = new LinkedHashMap<>(tokenService.createToken(loginUser));
        result.put("tenant_id", loginUser.getTenantId());
        result.put("membership_id", loginUser.getMembershipId());
        result.put("tenant_name", loginUser.getTenantName());
        result.put("available_tenants",
                loginUser.getAvailableTenants() == null ? List.of() : loginUser.getAvailableTenants());
        return result;
    }

    @DeleteMapping("logout")
    public R<?> logout(HttpServletRequest request)
    {
        String token = SecurityUtils.getToken(request);
        if (StringUtils.isNotEmpty(token))
        {
            String username = JwtUtils.getUserName(token);
            // 删除用户缓存记录
            AuthUtil.logoutByToken(token);
            // 记录用户退出日志
            sysLoginService.logout(username);
        }
        return R.ok();
    }

    @PostMapping("refresh")
    public R<?> refresh(HttpServletRequest request)
    {
        LoginUser loginUser = tokenService.getLoginUser(request);
        if (StringUtils.isNotNull(loginUser))
        {
            // 刷新令牌有效期
            tokenService.refreshToken(loginUser);
            return R.ok();
        }
        return R.ok();
    }

    @PostMapping("register")
    public R<?> register(@RequestBody RegisterBody registerBody)
    {
        // 用户注册
        sysLoginService.register(registerBody.getUsername(), registerBody.getPassword());
        return R.ok();
    }

    /**
     * 解锁屏幕
     */
    @PostMapping("/unlockscreen")
    public R<?> unlockScreen(@RequestBody UnLockBody unLockBody)
    {
        sysLoginService.unlock(unLockBody.getPassword());
        return R.ok();
    }
}

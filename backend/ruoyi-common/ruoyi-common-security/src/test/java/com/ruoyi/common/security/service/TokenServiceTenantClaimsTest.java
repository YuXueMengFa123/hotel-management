package com.ruoyi.common.security.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import java.util.Set;

import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.utils.JwtUtils;
import com.ruoyi.common.redis.service.RedisService;
import com.ruoyi.system.api.domain.SysUser;
import com.ruoyi.system.api.model.LoginUser;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TokenServiceTenantClaimsTest
{
    @Mock
    private RedisService redisService;

    @InjectMocks
    private TokenService tokenService;

    @BeforeAll
    static void configureJwtSecret()
    {
        JwtUtils.configure("unit-test-jwt-secret-that-is-long-enough-123456");
    }

    @Test
    void includesTenantContextAndNoPermissionsInJwt()
    {
        LoginUser loginUser = loginUser();
        loginUser.setTenantId(1001L);
        loginUser.setMembershipId(2001L);
        loginUser.setTenantVersion(7L);
        loginUser.setMembershipVersion(9L);
        loginUser.setPermissions(Set.of("hotel:order:list"));
        loginUser.setRoles(Set.of("TENANT_ADMIN"));

        Map<String, Object> tokenResult = tokenService.createToken(loginUser);
        Claims claims = JwtUtils.parseToken((String) tokenResult.get("access_token"));

        assertEquals("1001", JwtUtils.getValue(claims, SecurityConstants.TENANT_ID));
        assertEquals("2001", JwtUtils.getValue(claims, SecurityConstants.MEMBERSHIP_ID));
        assertEquals("7", JwtUtils.getValue(claims, SecurityConstants.TENANT_VERSION));
        assertEquals("9", JwtUtils.getValue(claims, SecurityConstants.MEMBERSHIP_VERSION));
        assertNull(claims.get("permissions"));
        assertNull(claims.get("roles"));
    }

    @Test
    void omitsTenantClaimsWhenNoTenantSelected()
    {
        Map<String, Object> tokenResult = tokenService.createToken(loginUser());
        Claims claims = JwtUtils.parseToken((String) tokenResult.get("access_token"));

        assertNull(claims.get(SecurityConstants.TENANT_ID));
        assertNull(claims.get(SecurityConstants.MEMBERSHIP_ID));
        assertNull(claims.get(SecurityConstants.TENANT_VERSION));
        assertNull(claims.get(SecurityConstants.MEMBERSHIP_VERSION));
    }

    private static LoginUser loginUser()
    {
        SysUser sysUser = new SysUser();
        sysUser.setUserId(3001L);
        sysUser.setUserName("alice");
        LoginUser loginUser = new LoginUser();
        loginUser.setSysUser(sysUser);
        return loginUser;
    }
}

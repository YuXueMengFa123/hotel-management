package com.ruoyi.common.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import com.ruoyi.common.core.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class JwtSecurityTest
{
    @AfterEach
    void clear()
    {
        JwtUtils.clearConfigurationForTests();
    }

    @Test
    void refusesToSignWithoutConfiguredSecret()
    {
        assertThrows(IllegalStateException.class,
                () -> JwtUtils.createToken(Map.of(SecurityConstants.USER_KEY, "u-1")));
    }

    @Test
    void refusesWeakSecret()
    {
        assertThrows(IllegalArgumentException.class, () -> JwtUtils.configure("too-short"));
        assertThrows(IllegalArgumentException.class, () -> JwtUtils.configure("   "));
    }

    @Test
    void signsAndParsesWithConfiguredSecret()
    {
        JwtUtils.configure("unit-test-jwt-secret-that-is-long-enough-123456");
        String token = JwtUtils.createToken(Map.of(SecurityConstants.USER_KEY, "u-1"));

        Claims claims = JwtUtils.parseToken(token);

        assertEquals("u-1", JwtUtils.getValue(claims, SecurityConstants.USER_KEY));
        assertTrue(token.split("\\.").length == 3);
    }
}

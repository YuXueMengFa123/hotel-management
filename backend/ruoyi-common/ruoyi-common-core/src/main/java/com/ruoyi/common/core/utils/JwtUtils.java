package com.ruoyi.common.core.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import javax.crypto.SecretKey;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.text.Convert;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Jwt工具类
 *
 * @author ruoyi
 */
public class JwtUtils
{
    /**
     * JWT HMAC 签名密钥，只能通过环境级配置初始化。
     */
    private static volatile SecretKey signingKey;

    /**
     * 从配置的秘钥派生签名密钥
     */
    public static synchronized void configure(String value)
    {
        if (value == null || value.isBlank())
        {
            throw new IllegalArgumentException("JWT signing secret is not configured (security.jwt.secret)");
        }
        if (value.length() < 32)
        {
            throw new IllegalArgumentException("JWT signing secret must be at least 32 characters");
        }
        signingKey = Keys.hmacShaKeyFor(digest(value));
    }

    private static SecretKey signingKey()
    {
        SecretKey key = signingKey;
        if (key == null)
        {
            throw new IllegalStateException("JWT signing secret is not configured (security.jwt.secret)");
        }
        return key;
    }

    /**
     * 仅供单元测试清理静态配置使用。
     */
    static synchronized void clearConfigurationForTests()
    {
        signingKey = null;
    }

    /**
     * 从配置的秘钥派生签名密钥
     */
    private static byte[] digest(String value)
    {
        try
        {
            return MessageDigest.getInstance("SHA-512").digest(value.getBytes(StandardCharsets.UTF_8));
        }
        catch (Exception e)
        {
            throw new IllegalStateException("SHA-512 not available", e);
        }
    }

    /**
     * 从数据声明生成令牌
     *
     * @param claims 数据声明
     * @return 令牌
     */
    public static String createToken(Map<String, Object> claims)
    {
        String token = Jwts.builder().claims(claims).signWith(signingKey(), Jwts.SIG.HS512).compact();
        return token;
    }

    /**
     * 从令牌中获取数据声明
     *
     * @param token 令牌
     * @return 数据声明
     */
    public static Claims parseToken(String token)
    {
        return Jwts.parser().verifyWith(signingKey()).build().parseSignedClaims(token).getPayload();
    }

    /**
     * 根据令牌获取用户标识
     * 
     * @param token 令牌
     * @return 用户ID
     */
    public static String getUserKey(String token)
    {
        Claims claims = parseToken(token);
        return getValue(claims, SecurityConstants.USER_KEY);
    }

    /**
     * 根据令牌获取用户标识
     * 
     * @param claims 身份信息
     * @return 用户ID
     */
    public static String getUserKey(Claims claims)
    {
        return getValue(claims, SecurityConstants.USER_KEY);
    }

    /**
     * 根据令牌获取用户ID
     * 
     * @param token 令牌
     * @return 用户ID
     */
    public static String getUserId(String token)
    {
        Claims claims = parseToken(token);
        return getValue(claims, SecurityConstants.DETAILS_USER_ID);
    }

    /**
     * 根据身份信息获取用户ID
     * 
     * @param claims 身份信息
     * @return 用户ID
     */
    public static String getUserId(Claims claims)
    {
        return getValue(claims, SecurityConstants.DETAILS_USER_ID);
    }

    /**
     * 根据令牌获取用户名
     * 
     * @param token 令牌
     * @return 用户名
     */
    public static String getUserName(String token)
    {
        Claims claims = parseToken(token);
        return getValue(claims, SecurityConstants.DETAILS_USERNAME);
    }

    /**
     * 根据身份信息获取用户名
     * 
     * @param claims 身份信息
     * @return 用户名
     */
    public static String getUserName(Claims claims)
    {
        return getValue(claims, SecurityConstants.DETAILS_USERNAME);
    }

    /**
     * 根据身份信息获取键值
     * 
     * @param claims 身份信息
     * @param key 键
     * @return 值
     */
    public static String getValue(Claims claims, String key)
    {
        return Convert.toStr(claims.get(key), "");
    }
}

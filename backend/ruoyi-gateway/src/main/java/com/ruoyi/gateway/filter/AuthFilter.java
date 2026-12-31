package com.ruoyi.gateway.filter;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import com.ruoyi.common.core.constant.CacheConstants;
import com.ruoyi.common.core.constant.Constants;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.constant.TokenConstants;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantScope;
import com.ruoyi.common.core.utils.JwtUtils;
import com.ruoyi.common.core.utils.ServletUtils;
import com.ruoyi.common.core.utils.StringUtils;
import com.ruoyi.common.core.utils.uuid.IdUtils;
import com.ruoyi.common.redis.service.RedisService;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.gateway.config.properties.HotelGatewayProperties;
import com.ruoyi.gateway.config.properties.IgnoreWhiteProperties;
import com.ruoyi.system.api.model.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import reactor.core.publisher.Mono;

/**
 * 网关鉴权
 *
 * @author ruoyi
 */
@Component
public class AuthFilter implements GlobalFilter, Ordered
{
    private static final Logger log = LoggerFactory.getLogger(AuthFilter.class);

    private static final long DEFAULT_CONTEXT_TTL_SECONDS = 120L;

    private final IgnoreWhiteProperties ignoreWhite;
    private final RedisService redisService;
    private final TenantAuthzVersionService versionService;
    private final ObjectProvider<HotelContextSigner> signerProvider;
    private final HotelGatewayProperties gatewayProperties;
    private final ObjectProvider<HotelAuditClient> auditProvider;

    public AuthFilter(IgnoreWhiteProperties ignoreWhite, RedisService redisService,
            TenantAuthzVersionService versionService, ObjectProvider<HotelContextSigner> signerProvider,
            HotelGatewayProperties gatewayProperties)
    {
        this(ignoreWhite, redisService, versionService, signerProvider, gatewayProperties, null);
    }

    @Autowired
    public AuthFilter(IgnoreWhiteProperties ignoreWhite, RedisService redisService,
            TenantAuthzVersionService versionService, ObjectProvider<HotelContextSigner> signerProvider,
            HotelGatewayProperties gatewayProperties, ObjectProvider<HotelAuditClient> auditProvider)
    {
        this.ignoreWhite = ignoreWhite;
        this.redisService = redisService;
        this.versionService = versionService;
        this.signerProvider = signerProvider;
        this.gatewayProperties = gatewayProperties;
        this.auditProvider = auditProvider;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain)
    {
        // AuthFilter 本身也做一次离线清理，防止后续增加过滤器顺序变化时漏清。
        ServerHttpRequest request = HotelHeaderSanitizer.sanitize(exchange.getRequest());
        ServerWebExchange sanitizedExchange = exchange.mutate().request(request).build();
        ServerHttpRequest.Builder mutate = request.mutate();

        String url = request.getURI().getPath();
        // 跳过不需要验证的路径；白名单路径也已经完成不可信身份头清理。
        if (StringUtils.matches(url, ignoreWhite.getWhites()))
        {
            return chain.filter(sanitizedExchange);
        }
        String token = getToken(request);
        if (StringUtils.isEmpty(token))
        {
            return unauthorizedResponse(sanitizedExchange, "令牌不能为空");
        }
        Claims claims;
        try
        {
            claims = JwtUtils.parseToken(token);
        }
        catch (JwtException | IllegalArgumentException | IllegalStateException e)
        {
            return unauthorizedResponse(sanitizedExchange, "令牌验证失败");
        }
        if (claims == null)
        {
            return unauthorizedResponse(sanitizedExchange, "令牌已过期或验证不正确！");
        }
        String userkey = JwtUtils.getUserKey(claims);
        if (StringUtils.isEmpty(userkey))
        {
            return unauthorizedResponse(sanitizedExchange, "令牌验证失败");
        }

        boolean islogin;
        try
        {
            islogin = redisService.hasKey(getTokenKey(userkey));
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]读取登录缓存失败", e);
            return serviceUnavailableResponse(sanitizedExchange, "登录状态校验失败");
        }
        if (!islogin)
        {
            return unauthorizedResponse(sanitizedExchange, "登录状态已过期");
        }

        LoginUser loginUser;
        try
        {
            loginUser = redisService.getCacheObject(getTokenKey(userkey));
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]读取登录用户失败", e);
            return serviceUnavailableResponse(sanitizedExchange, "登录状态校验失败");
        }
        if (loginUser == null)
        {
            return unauthorizedResponse(sanitizedExchange, "登录状态已过期");
        }

        String userid = JwtUtils.getUserId(claims);
        String username = JwtUtils.getUserName(claims);
        if (StringUtils.isEmpty(userid) || StringUtils.isEmpty(username))
        {
            return unauthorizedResponse(sanitizedExchange, "令牌验证失败");
        }
        if (!identityMatches(claims, loginUser))
        {
            return unauthorizedResponse(sanitizedExchange, "令牌与登录用户不一致");
        }

        String audience = resolveAudience(sanitizedExchange);
        if (isPlatformRoute(url))
        {
            Mono<Void> rejected = attachPlatformContext(sanitizedExchange, request, mutate, loginUser, audience);
            if (rejected != null)
            {
                return rejected;
            }
        }
        else if (isHotelAudience(audience))
        {
            Mono<Void> rejected = attachHotelContext(sanitizedExchange, request, mutate, loginUser, audience);
            if (rejected != null)
            {
                return rejected;
            }
        }

        // 设置用户信息到请求
        addHeader(mutate, SecurityConstants.USER_KEY, userkey);
        addHeader(mutate, SecurityConstants.DETAILS_USER_ID, userid);
        addHeader(mutate, SecurityConstants.DETAILS_USERNAME, username);
        // 内部请求来源参数清除；HotelHeaderSanitizer 已在前面移除，这里只做防御。
        removeHeader(mutate, SecurityConstants.FROM_SOURCE);
        return chain.filter(sanitizedExchange.mutate().request(mutate.build()).build());
    }

    /**
     * 平台级跨租户路由：只有拥有系统权限的用户才签发 PLATFORM 上下文；拒绝事件必须同步写审计，审计失败返回 503。
     */
    private Mono<Void> attachPlatformContext(ServerWebExchange exchange, ServerHttpRequest request,
            ServerHttpRequest.Builder mutate, LoginUser loginUser, String audience)
    {
        if (!"hotel-platform".equals(audience))
        {
            return auditAndForbidden(exchange, loginUser, request.getURI().getPath(),
                    "平台级路由目标不正确", "audience=hotel-platform");
        }
        if (!hasPermission(loginUser, SecurityConstants.PLATFORM_CROSS_TENANT_PERMISSION))
        {
            return auditAndForbidden(exchange, loginUser, request.getURI().getPath(),
                    "缺少平台级跨租户权限", SecurityConstants.PLATFORM_CROSS_TENANT_PERMISSION);
        }
        HotelContextSigner signer = signerProvider.getIfAvailable();
        if (signer == null)
        {
            log.error("[鉴权异常处理]平台内部上下文签发器未配置");
            return serviceUnavailableResponse(exchange, "酒店内部上下文签发器未配置");
        }
        long issuedAt = Instant.now().getEpochSecond();
        long ttl = gatewayProperties.getContextTtlSeconds() > 0
                ? gatewayProperties.getContextTtlSeconds() : DEFAULT_CONTEXT_TTL_SECONDS;
        HotelContextClaims contextClaims = HotelContextClaims.builder()
                .version(1)
                .issuer(signer.getIssuer())
                .audience(audience)
                .origin(signer.getIssuer())
                .principalType(PrincipalType.PLATFORM)
                .userId(loginUser.getUserid())
                .traceId(IdUtils.fastUUID())
                .clientSource(gatewayProperties.resolveClientSource(audience))
                .permissions(loginUser.getPermissions())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt + ttl)
                .build();
        String contextToken;
        try
        {
            contextToken = signer.sign(contextClaims);
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]平台内部上下文签发失败", e);
            return serviceUnavailableResponse(exchange, "酒店内部上下文签发失败");
        }
        mutate.header(SecurityConstants.HOTEL_CONTEXT, contextToken);
        return null;
    }

    private Mono<Void> auditAndForbidden(ServerWebExchange exchange, LoginUser loginUser, String path,
            String reason, String requiredPermission)
    {
        try
        {
            HotelAuditClient auditClient = auditProvider == null ? null : auditProvider.getIfAvailable();
            if (auditClient == null)
            {
                throw new IllegalStateException("审计写入客户端未配置");
            }
            AuditEvent event = new AuditEvent();
            event.setOperatorId(loginUser.getUserid());
            event.setOperatorType("USER");
            event.setBusinessType("ACCESS_DENIED");
            event.setAction("ACCESS");
            event.setBusinessId(path);
            event.setResultStatus("DENIED");
            event.setRequestId(StringUtils.isEmpty(exchange.getRequest().getId()) ? IdUtils.fastUUID()
                    : exchange.getRequest().getId());
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("tenantIdReason", "平台级跨租户访问不绑定单一租户");
            detail.put("targetPath", path);
            detail.put("requiredPermission", requiredPermission);
            detail.put("reason", reason);
            event.setDetail(detail);
            auditClient.record(event);
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]平台越权审计写入失败", e);
            return serviceUnavailableResponse(exchange, "审计写入失败");
        }
        return forbiddenResponse(exchange, reason);
    }

    private boolean isPlatformRoute(String url)
    {
        return StringUtils.matches(url, gatewayProperties.getPlatformPaths());
    }

    private boolean hasPermission(LoginUser loginUser, String permission)
    {
        return loginUser.getPermissions() != null
                && (loginUser.getPermissions().contains(permission)
                        || loginUser.getPermissions().contains(Constants.ALL_PERMISSION));
    }

    /**
     * 酒店路由签发上下文；返回非 null 表示请求应被终止。任何无法完成版本校验或签发的情况都失败关闭。
     */
    private Mono<Void> attachHotelContext(ServerWebExchange exchange, ServerHttpRequest request,
            ServerHttpRequest.Builder mutate, LoginUser loginUser, String audience)
    {
        if (loginUser.getTenantId() == null || loginUser.getMembershipId() == null)
        {
            return forbiddenResponse(exchange, "当前登录状态未选择租户");
        }

        Long currentTenantVersion;
        Long currentMembershipVersion;
        try
        {
            currentTenantVersion = versionService.getTenantVersion(loginUser.getTenantId());
            currentMembershipVersion = versionService.getMembershipVersion(loginUser.getTenantId(),
                    loginUser.getMembershipId());
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]读取租户授权版本失败", e);
            return serviceUnavailableResponse(exchange, "租户授权版本校验失败");
        }

        if (loginUser.getTenantVersion() == null || loginUser.getMembershipVersion() == null
                || !Objects.equals(currentTenantVersion, loginUser.getTenantVersion())
                || !Objects.equals(currentMembershipVersion, loginUser.getMembershipVersion()))
        {
            return unauthorizedResponse(exchange, "租户授权状态已变化，请重新登录或切换租户");
        }

        HotelContextSigner signer = signerProvider.getIfAvailable();
        if (signer == null)
        {
            log.error("[鉴权异常处理]酒店内部上下文签发器未配置");
            return serviceUnavailableResponse(exchange, "酒店内部上下文签发器未配置");
        }

        String clientSource = gatewayProperties.resolveClientSource(audience);
        long issuedAt = Instant.now().getEpochSecond();
        long ttl = gatewayProperties.getContextTtlSeconds() > 0
                ? gatewayProperties.getContextTtlSeconds() : DEFAULT_CONTEXT_TTL_SECONDS;
        TenantScope scope = null;
        if (StringUtils.isNotEmpty(loginUser.getScopeType()))
        {
            scope = new TenantScope(loginUser.getScopeType(), loginUser.getScopeMerchantIds(),
                    loginUser.getScopeStoreIds());
        }
        HotelContextClaims contextClaims = HotelContextClaims.builder()
                .version(1)
                .issuer(signer.getIssuer())
                .audience(audience)
                .origin(signer.getIssuer())
                .principalType(PrincipalType.USER)
                .tenantId(loginUser.getTenantId())
                .membershipId(loginUser.getMembershipId())
                .userId(loginUser.getUserid())
                .traceId(IdUtils.fastUUID())
                .scope(scope)
                .clientSource(clientSource)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt + ttl)
                .build();
        String contextToken;
        try
        {
            contextToken = signer.sign(contextClaims);
        }
        catch (RuntimeException e)
        {
            log.error("[鉴权异常处理]酒店内部上下文签发失败", e);
            return serviceUnavailableResponse(exchange, "酒店内部上下文签发失败");
        }
        mutate.header(SecurityConstants.HOTEL_CONTEXT, contextToken);
        return null;
    }

    private boolean identityMatches(Claims claims, LoginUser loginUser)
    {
        return Objects.equals(claimLong(claims, SecurityConstants.DETAILS_USER_ID), loginUser.getUserid())
                && Objects.equals(claimString(claims, SecurityConstants.DETAILS_USERNAME),
                        loginUser.getUsername())
                && Objects.equals(claimLong(claims, SecurityConstants.TENANT_ID), loginUser.getTenantId())
                && Objects.equals(claimLong(claims, SecurityConstants.MEMBERSHIP_ID),
                        loginUser.getMembershipId())
                && Objects.equals(claimLong(claims, SecurityConstants.TENANT_VERSION),
                        loginUser.getTenantVersion())
                && Objects.equals(claimLong(claims, SecurityConstants.MEMBERSHIP_VERSION),
                        loginUser.getMembershipVersion());
    }

    private String claimString(Claims claims, String name)
    {
        Object value = claims.get(name);
        return value == null ? null : String.valueOf(value);
    }

    private Long claimLong(Claims claims, String name)
    {
        Object value = claims.get(name);
        if (value == null)
        {
            return null;
        }
        if (value instanceof Number number)
        {
            return number.longValue();
        }
        try
        {
            return Long.parseLong(String.valueOf(value));
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private String resolveAudience(ServerWebExchange exchange)
    {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        if (route == null)
        {
            return null;
        }
        Object metadataAudience = route.getMetadata() == null ? null : route.getMetadata().get("audience");
        if (metadataAudience != null && hasText(String.valueOf(metadataAudience)))
        {
            return String.valueOf(metadataAudience);
        }
        if (route.getUri() != null && hasText(route.getUri().getHost()))
        {
            return route.getUri().getHost();
        }
        return route.getId();
    }

    private boolean isHotelAudience(String audience)
    {
        return audience != null && audience.toLowerCase(Locale.ROOT).startsWith("hotel-");
    }

    private boolean hasText(String value)
    {
        return value != null && !value.isBlank();
    }

    private void addHeader(ServerHttpRequest.Builder mutate, String name, Object value)
    {
        if (value == null)
        {
            return;
        }
        String valueStr = value.toString();
        String valueEncode = ServletUtils.urlEncode(valueStr);
        mutate.header(name, valueEncode);
    }

    private void removeHeader(ServerHttpRequest.Builder mutate, String name)
    {
        mutate.headers(httpHeaders -> httpHeaders.remove(name)).build();
    }

    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String msg)
    {
        log.error("[鉴权异常处理]请求路径:{},错误信息:{}", exchange.getRequest().getPath(), msg);
        return ServletUtils.webFluxResponseWriter(exchange.getResponse(), msg, HttpStatus.UNAUTHORIZED);
    }

    private Mono<Void> forbiddenResponse(ServerWebExchange exchange, String msg)
    {
        log.error("[鉴权异常处理]请求路径:{},错误信息:{}", exchange.getRequest().getPath(), msg);
        return ServletUtils.webFluxResponseWriter(exchange.getResponse(), msg, HttpStatus.FORBIDDEN);
    }

    private Mono<Void> serviceUnavailableResponse(ServerWebExchange exchange, String msg)
    {
        log.error("[鉴权异常处理]请求路径:{},错误信息:{}", exchange.getRequest().getPath(), msg);
        return ServletUtils.webFluxResponseWriter(exchange.getResponse(), msg, HttpStatus.SERVICE_UNAVAILABLE);
    }

    /**
     * 获取缓存key
     */
    private String getTokenKey(String token)
    {
        return CacheConstants.LOGIN_TOKEN_KEY + token;
    }

    /**
     * 获取请求token
     */
    private String getToken(ServerHttpRequest request)
    {
        String token = request.getHeaders().getFirst(SecurityConstants.AUTHORIZATION_HEADER);
        // 如果前端设置了令牌前缀，则裁剪掉前缀
        if (StringUtils.isNotEmpty(token) && token.startsWith(TokenConstants.PREFIX))
        {
            token = token.replaceFirst(TokenConstants.PREFIX, StringUtils.EMPTY);
        }
        return token;
    }

    @Override
    public int getOrder()
    {
        return -200;
    }
}

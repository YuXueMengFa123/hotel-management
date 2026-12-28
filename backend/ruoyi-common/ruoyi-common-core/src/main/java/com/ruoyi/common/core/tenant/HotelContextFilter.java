package com.ruoyi.common.core.tenant;

import java.io.IOException;
import java.util.List;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;

/**
 * 酒店服务下游入口的统一租户上下文过滤器。
 *
 * <p>受保护接口必须携带可验签且 audience 为当前服务的 {@code X-Hotel-Context}；
 * 白名单接口不建立租户上下文。请求结束后（含异常）清除上下文与 MDC traceId。</p>
 */
public class HotelContextFilter extends OncePerRequestFilter
{
    private static final Logger log = LoggerFactory.getLogger(HotelContextFilter.class);

    private final HotelContextVerifier verifier;

    private final String audience;

    private final List<String> publicPaths;

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public HotelContextFilter(HotelContextVerifier verifier, String audience, List<String> publicPaths)
    {
        this.verifier = verifier;
        this.audience = audience == null || audience.isBlank() ? "unknown-service" : audience;
        this.publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException
    {
        String path = request.getRequestURI();
        String traceId = null;
        boolean failed = false;
        TenantContextHolder.clear();
        MDC.remove("traceId");
        try
        {
            if (isPublicPath(path))
            {
                filterChain.doFilter(request, response);
                return;
            }
            String token = request.getHeader(SecurityConstants.HOTEL_CONTEXT);
            if (token == null || token.isBlank())
            {
                reject(response, HttpServletResponse.SC_UNAUTHORIZED, "缺少租户上下文");
                return;
            }
            HotelContextClaims claims;
            try
            {
                claims = verifier.verify(token, audience);
            }
            catch (RuntimeException e)
            {
                log.warn("租户上下文验签失败 path={} reason={}", path, e.getMessage());
                reject(response, HttpServletResponse.SC_UNAUTHORIZED, "租户上下文无效");
                return;
            }
            TenantContext context = claims.toTenantContext();
            traceId = context.traceId();
            TenantContextHolder.set(context);
            MDC.put("traceId", traceId);
            filterChain.doFilter(request, response);
        }
        catch (IOException | ServletException | RuntimeException e)
        {
            failed = true;
            log.warn("酒店服务请求处理失败 path={} traceId={} reason={}", path, traceId, e.getMessage());
            throw e;
        }
        finally
        {
            TenantContextHolder.clear();
            MDC.remove("traceId");
            if (failed)
            {
                log.warn("租户上下文异常路径已清理 path={} traceId={}", path, traceId);
            }
            else
            {
                log.debug("租户上下文已清理 path={} traceId={}", path, traceId);
            }
        }
    }

    private boolean isPublicPath(String path)
    {
        for (String pattern : publicPaths)
        {
            if (pathMatcher.match(pattern, path))
            {
                return true;
            }
        }
        return false;
    }

    private void reject(HttpServletResponse response, int status, String message) throws IOException
    {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().print(JSON.toJSONString(R.fail(status, message)));
    }
}

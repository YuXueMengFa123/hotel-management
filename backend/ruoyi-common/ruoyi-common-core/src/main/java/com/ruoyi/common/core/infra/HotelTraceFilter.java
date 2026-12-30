package com.ruoyi.common.core.infra;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 酒店服务统一链路追踪过滤器。
 *
 * <p>优先沿用入口传入的合法 {@code X-Trace-Id}，否则生成新的 traceId；请求期间写入 MDC，
 * 响应中回写同一 traceId，结束后清理，避免线程复用污染。</p>
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HotelTraceFilter extends OncePerRequestFilter
{
    public static final String TRACE_HEADER = "X-Trace-Id";
    private static final Pattern VALID_TRACE = Pattern.compile("^[A-Za-z0-9._-]{8,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException
    {
        String candidate = request.getHeader(TRACE_HEADER);
        String traceId = candidate != null && VALID_TRACE.matcher(candidate).matches()
                ? candidate : UUID.randomUUID().toString();
        MDC.put("traceId", traceId);
        response.setHeader(TRACE_HEADER, traceId);
        try
        {
            filterChain.doFilter(request, response);
        }
        finally
        {
            MDC.remove("traceId");
        }
    }
}

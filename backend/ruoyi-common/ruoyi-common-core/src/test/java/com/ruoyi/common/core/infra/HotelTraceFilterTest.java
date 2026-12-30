package com.ruoyi.common.core.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class HotelTraceFilterTest
{
    @AfterEach
    void clear()
    {
        MDC.remove("traceId");
    }

    @Test
    void carriesValidTraceIdAcrossRequestAndClearsMdc()
            throws Exception
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HotelTraceFilter.TRACE_HEADER, "trace-abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        new HotelTraceFilter().doFilter(request, response, (req, res) -> {
            assertEquals("trace-abc-123", MDC.get("traceId"));
        });
        assertEquals("trace-abc-123", response.getHeader(HotelTraceFilter.TRACE_HEADER));
        assertNull(MDC.get("traceId"));
    }

    @Test
    void replacesInvalidTraceHeaderAndClearsOnException()
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HotelTraceFilter.TRACE_HEADER, "bad trace\u0000id");
        MockHttpServletResponse response = new MockHttpServletResponse();
        try
        {
            new HotelTraceFilter().doFilter(request, response, (req, res) -> {
                throw new IllegalStateException("boom");
            });
        }
        catch (Exception ignored)
        {
        }
        assertNotNull(response.getHeader(HotelTraceFilter.TRACE_HEADER));
        assertTrue(response.getHeader(HotelTraceFilter.TRACE_HEADER).matches("[0-9a-f-]{36}"));
        assertNull(MDC.get("traceId"));
    }
}

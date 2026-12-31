package com.ruoyi.hotel.platform.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.hotel.platform.service.CityInternalView;
import com.ruoyi.hotel.platform.service.PlatformCityService;
import com.ruoyi.hotel.platform.service.PlatformRequestSupport;

@RestController
@RequestMapping("/internal/cities")
public class InternalCityController
{
    private final PlatformRequestSupport support;
    private final PlatformCityService service;

    public InternalCityController(PlatformRequestSupport support, PlatformCityService service)
    {
        this.support = support;
        this.service = service;
    }

    @GetMapping("/{cityCode}")
    public R<CityInternalView> get(@PathVariable("cityCode") String cityCode,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.callService(hotelContext, "GET", "/internal/cities/" + cityCode,
                () -> service.getInternal(cityCode));
    }
}

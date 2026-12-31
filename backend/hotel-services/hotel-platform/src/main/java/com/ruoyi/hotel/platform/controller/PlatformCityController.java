package com.ruoyi.hotel.platform.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.hotel.platform.service.CityStatusRequest;
import com.ruoyi.hotel.platform.service.PageResult;
import com.ruoyi.hotel.platform.service.PlatformCityCreateRequest;
import com.ruoyi.hotel.platform.service.PlatformCityService;
import com.ruoyi.hotel.platform.service.PlatformCityUpdateRequest;
import com.ruoyi.hotel.platform.service.PlatformCityView;
import com.ruoyi.hotel.platform.service.PlatformPermissions;
import com.ruoyi.hotel.platform.service.PlatformRequestSupport;

@RestController
@RequestMapping("/platform/cities")
public class PlatformCityController
{
    private final PlatformRequestSupport support;
    private final PlatformCityService service;

    public PlatformCityController(PlatformRequestSupport support, PlatformCityService service)
    {
        this.support = support;
        this.service = service;
    }

    @GetMapping
    public R<PageResult<PlatformCityView>> list(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "pageNum", required = false) Integer pageNum,
            @RequestParam(value = "pageSize", required = false) Integer pageSize,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "GET", "/platform/cities", PlatformPermissions.CITY_READ, null, null,
                claims -> service.list(keyword, status, pageNum, pageSize));
    }

    @PostMapping
    public R<PlatformCityView> create(@RequestBody(required = false) PlatformCityCreateRequest request,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "POST", "/platform/cities", PlatformPermissions.CITY_CREATE, "CITY_CREATED",
                "CREATE", (HotelContextClaims claims) -> service.create(request, claims));
    }

    @PutMapping("/{cityId}")
    public R<PlatformCityView> update(@PathVariable("cityId") Long cityId,
            @RequestBody(required = false) PlatformCityUpdateRequest request,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "PUT", "/platform/cities/" + cityId, PlatformPermissions.CITY_UPDATE,
                "CITY_UPDATED", "UPDATE", (HotelContextClaims claims) -> service.update(cityId, request, claims));
    }

    @PostMapping("/{cityId}/status")
    public R<PlatformCityView> updateStatus(@PathVariable("cityId") Long cityId,
            @RequestBody(required = false) CityStatusRequest request,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "POST", "/platform/cities/" + cityId + "/status",
                PlatformPermissions.CITY_STATUS, "CITY_STATUS_CHANGED", "STATUS_CHANGE",
                (HotelContextClaims claims) -> service.updateStatus(cityId, request, claims));
    }
}

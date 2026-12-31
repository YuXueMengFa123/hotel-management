package com.ruoyi.hotel.platform.controller;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.hotel.platform.service.PlatformConfigService;
import com.ruoyi.hotel.platform.service.PlatformConfigUpdateRequest;
import com.ruoyi.hotel.platform.service.PlatformConfigView;
import com.ruoyi.hotel.platform.service.PlatformPermissions;
import com.ruoyi.hotel.platform.service.PlatformRequestSupport;

@RestController
@RequestMapping("/platform/configs")
public class PlatformConfigController
{
    private final PlatformRequestSupport support;
    private final PlatformConfigService service;

    public PlatformConfigController(PlatformRequestSupport support, PlatformConfigService service)
    {
        this.support = support;
        this.service = service;
    }

    @GetMapping
    public R<List<PlatformConfigView>> list(
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "GET", "/platform/configs", PlatformPermissions.CONFIG_READ, null, null,
                claims -> service.list());
    }

    @GetMapping("/{configKey}")
    public R<PlatformConfigView> get(@PathVariable("configKey") String configKey,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "GET", "/platform/configs/" + configKey, PlatformPermissions.CONFIG_READ,
                null, null, claims -> service.get(configKey));
    }

    @PutMapping("/{configKey}")
    public R<PlatformConfigView> update(@PathVariable("configKey") String configKey,
            @RequestBody(required = false) PlatformConfigUpdateRequest request,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        return support.call(hotelContext, "PUT", "/platform/configs/" + configKey,
                PlatformPermissions.CONFIG_UPDATE, "PLATFORM_CONFIG_UPDATED", "UPDATE",
                (HotelContextClaims claims) -> service.update(configKey, request, claims));
    }
}

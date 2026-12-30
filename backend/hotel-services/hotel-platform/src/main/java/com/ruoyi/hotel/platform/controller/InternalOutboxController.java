package com.ruoyi.hotel.platform.controller;

import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.outbox.HotelOutboxEvent;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;

/**
 * FAILED Outbox 事件的人工查询/重放入口。仅接受 aud=hotel-platform 的 SERVICE 上下文。
 */
@RestController
@RequestMapping("/internal/outbox")
public class InternalOutboxController
{
    private static final String AUDIENCE = "hotel-platform";
    private static final int MAX_FAILED_BATCH = 200;

    private final HotelContextVerifier verifier;
    private final HotelOutboxRepository outboxRepository;

    public InternalOutboxController(HotelContextVerifier verifier, HotelOutboxRepository outboxRepository)
    {
        this.verifier = verifier;
        this.outboxRepository = outboxRepository;
    }

    @GetMapping("/failed")
    public R<List<HotelOutboxEvent>> failed(
            @RequestParam(value = "limit", defaultValue = "50") int limit,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        if (!isService(hotelContext))
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        int safeLimit = Math.max(1, Math.min(limit, MAX_FAILED_BATCH));
        return R.ok(outboxRepository.findFailed(safeLimit));
    }

    @PostMapping("/{id}/replay")
    public R<Integer> replay(@PathVariable("id") long id,
            @RequestHeader(value = SecurityConstants.HOTEL_CONTEXT, required = false) String hotelContext)
    {
        if (!isService(hotelContext))
        {
            return R.fail(HttpStatus.FORBIDDEN, "仅允许服务身份调用");
        }
        return R.ok(outboxRepository.replayFailed(id, Instant.now()));
    }

    private boolean isService(String hotelContext)
    {
        try
        {
            HotelContextClaims claims = verifier.verify(hotelContext, AUDIENCE);
            return claims.principalType() == PrincipalType.SERVICE;
        }
        catch (HotelContextVerificationException e)
        {
            return false;
        }
    }
}

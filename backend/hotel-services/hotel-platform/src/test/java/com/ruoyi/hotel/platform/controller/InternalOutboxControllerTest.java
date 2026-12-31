package com.ruoyi.hotel.platform.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.outbox.HotelOutboxEvent;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.PrincipalType;

class InternalOutboxControllerTest
{
    private final HotelContextVerifier verifier = mock(HotelContextVerifier.class);
    private final HotelOutboxRepository repository = mock(HotelOutboxRepository.class);
    private final InternalOutboxController controller = new InternalOutboxController(verifier, repository);

    @Test
    void onlyServiceContextMayListOrReplayFailedEvents() throws Exception
    {
        when(verifier.verify(anyString(), anyString())).thenThrow(new HotelContextVerificationException("bad"));
        assertEquals(HttpStatus.FORBIDDEN, controller.failed(50, "bad").getCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.replay(40L, "bad").getCode());
        verify(repository, never()).findFailed(anyInt());
        verify(repository, never()).replayFailed(anyLong(), org.mockito.ArgumentMatchers.any(Instant.class));
    }

    @Test
    void serviceContextListsAndReplaysFailedEvents() throws Exception
    {
        long now = Instant.now().getEpochSecond();
        when(verifier.verify("service-token", "hotel-platform")).thenReturn(
                new HotelContextClaims(1, "ruoyi-auth", "hotel-platform", "ruoyi-auth",
                        PrincipalType.SERVICE, null, null, null, "trace", null, "hotel-platform", now, now + 300,
                        java.util.Set.of()));
        HotelOutboxEvent event = new HotelOutboxEvent(40L, 1002L, "trace", "event-1", "MEMBERSHIP", "2002",
                "MEMBERSHIP_ROLE_GRANTED", "{}", 2);
        when(repository.findFailed(200)).thenReturn(List.of(event));
        when(repository.replayFailed(anyLong(), org.mockito.ArgumentMatchers.any(Instant.class))).thenReturn(1);

        R<List<HotelOutboxEvent>> failed = controller.failed(500, "service-token");
        assertEquals(200, failed.getCode());
        assertEquals(1, failed.getData().size());
        assertEquals(1, controller.replay(40L, "service-token").getData());
    }
}

package com.ticketbooking.booking.hold;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HoldResponse(
        UUID holdId,
        UUID showId,
        List<HoldSeat> seats,
        BigDecimal totalAmount,
        OffsetDateTime expiresAt,
        long secondsRemaining) {

    public static HoldResponse from(HoldInfo info, long secondsRemaining) {
        return new HoldResponse(
                info.holdId(), info.showId(), info.seats(), info.totalAmount(), info.expiresAt(), secondsRemaining);
    }
}

package com.ticketbooking.booking.hold;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HoldInfo(
        UUID holdId,
        UUID userId,
        UUID showId,
        List<HoldSeat> seats,
        BigDecimal totalAmount,
        OffsetDateTime expiresAt) {
}

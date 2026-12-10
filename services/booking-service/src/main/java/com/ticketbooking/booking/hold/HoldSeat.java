package com.ticketbooking.booking.hold;

import java.math.BigDecimal;
import java.util.UUID;

public record HoldSeat(UUID seatId, String label, String seatType, BigDecimal price) {
}

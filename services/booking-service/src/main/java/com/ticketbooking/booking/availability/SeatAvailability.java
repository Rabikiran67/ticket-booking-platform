package com.ticketbooking.booking.availability;

import java.math.BigDecimal;
import java.util.UUID;

public record SeatAvailability(UUID seatId, String label, String seatType, BigDecimal price, String status) {
}

package com.ticketbooking.booking.booking;

import java.util.UUID;

public record ActiveSeat(UUID seatId, BookingStatus status) {
}

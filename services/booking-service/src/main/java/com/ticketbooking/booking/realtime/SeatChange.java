package com.ticketbooking.booking.realtime;

import java.util.UUID;

public record SeatChange(UUID seatId, String status) {
}

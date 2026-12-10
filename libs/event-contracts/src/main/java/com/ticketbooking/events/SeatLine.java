package com.ticketbooking.events;

import java.math.BigDecimal;

public record SeatLine(String label, String seatType, BigDecimal price) {
}

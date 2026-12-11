package com.ticketbooking.booking.realtime;

/**
 * Raised when seats change. A listener sends it only after the database transaction commits.
 * A hold has no database transaction, so the same listener runs immediately in that case.
 */
public record SeatChanged(SeatUpdateMessage message) {
}

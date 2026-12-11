package com.ticketbooking.events;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record BookingConfirmed(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID bookingId,
        UUID userId,
        String userEmail,
        UUID showId,
        String eventTitle,
        String venueName,
        String screenName,
        OffsetDateTime showStartTime,
        List<SeatLine> seats,
        BigDecimal totalAmount,
        String ticketToken) {

    public static BookingConfirmed of(
            UUID bookingId,
            UUID userId,
            String userEmail,
            UUID showId,
            String eventTitle,
            String venueName,
            String screenName,
            OffsetDateTime showStartTime,
            List<SeatLine> seats,
            BigDecimal totalAmount,
            String ticketToken) {
        return new BookingConfirmed(
                EventIds.id(), "BookingConfirmed", EventIds.VERSION, EventIds.now(),
                bookingId, userId, userEmail, showId, eventTitle, venueName, screenName,
                showStartTime, seats, totalAmount, ticketToken);
    }
}

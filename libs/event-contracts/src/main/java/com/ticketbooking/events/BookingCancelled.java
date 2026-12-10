package com.ticketbooking.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BookingCancelled(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID bookingId,
        UUID userId,
        String userEmail,
        String eventTitle,
        OffsetDateTime showStartTime,
        String reason,
        boolean refundExpected) {

    public static BookingCancelled of(
            UUID bookingId,
            UUID userId,
            String userEmail,
            String eventTitle,
            OffsetDateTime showStartTime,
            String reason,
            boolean refundExpected) {
        return new BookingCancelled(
                EventIds.id(), "BookingCancelled", EventIds.VERSION, EventIds.now(),
                bookingId, userId, userEmail, eventTitle, showStartTime, reason, refundExpected);
    }
}

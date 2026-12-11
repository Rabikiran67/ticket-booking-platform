package com.ticketbooking.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RefundSucceeded(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        long amountMinor,
        String currency) {

    public static RefundSucceeded of(UUID paymentId, UUID bookingId, long amountMinor, String currency) {
        return new RefundSucceeded(
                EventIds.id(), "RefundSucceeded", EventIds.VERSION, EventIds.now(),
                paymentId, bookingId, amountMinor, currency);
    }
}

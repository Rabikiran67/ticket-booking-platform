package com.ticketbooking.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PaymentSucceeded(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        long amountMinor,
        String currency) {

    public static PaymentSucceeded of(UUID paymentId, UUID bookingId, long amountMinor, String currency) {
        return new PaymentSucceeded(
                EventIds.id(), "PaymentSucceeded", EventIds.VERSION, EventIds.now(),
                paymentId, bookingId, amountMinor, currency);
    }
}

package com.ticketbooking.events;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PaymentFailed(
        UUID eventId,
        String eventType,
        int version,
        OffsetDateTime occurredAt,
        UUID paymentId,
        UUID bookingId,
        long amountMinor,
        String currency) {

    public static PaymentFailed of(UUID paymentId, UUID bookingId, long amountMinor, String currency) {
        return new PaymentFailed(
                EventIds.id(), "PaymentFailed", EventIds.VERSION, EventIds.now(),
                paymentId, bookingId, amountMinor, currency);
    }
}

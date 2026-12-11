package com.ticketbooking.booking.catalog;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CatalogShow(
        UUID id,
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        String status,
        EventSummary event,
        String venueName,
        String screenName,
        List<Price> prices) {

    public record EventSummary(UUID id, String title) {
    }

    public record Price(String seatType, BigDecimal price) {
    }
}

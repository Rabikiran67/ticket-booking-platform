package com.ticketbooking.booking.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CatalogSeatLayout(UUID showId, String screenName, List<Row> rows) {

    public record Row(String rowLabel, List<Seat> seats) {
    }

    public record Seat(UUID id, int seatNumber, String seatType, BigDecimal price) {
    }
}

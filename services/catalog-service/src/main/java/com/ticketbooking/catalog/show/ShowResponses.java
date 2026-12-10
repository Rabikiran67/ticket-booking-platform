package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ShowResponses {

    private ShowResponses() {
    }

    public record ShowSummary(
            UUID id, OffsetDateTime startTime, OffsetDateTime endTime, String screenName, String status) {
    }

    public record VenueShows(UUID venueId, String venueName, String city, List<ShowSummary> shows) {
    }

    public record EventShowsResponse(UUID eventId, List<VenueShows> venues) {
    }

    public record PriceLine(String seatType, BigDecimal price) {
    }

    public record ShowDetails(
            UUID id,
            OffsetDateTime startTime,
            OffsetDateTime endTime,
            String status,
            EventSummary event,
            UUID venueId,
            String venueName,
            String city,
            String screenName,
            List<PriceLine> prices) {
    }

    public record SeatView(UUID id, int seatNumber, String seatType, BigDecimal price) {
    }

    public record SeatRow(String rowLabel, List<SeatView> seats) {
    }

    public record SeatLayout(UUID showId, String screenName, List<SeatRow> rows) {
    }
}

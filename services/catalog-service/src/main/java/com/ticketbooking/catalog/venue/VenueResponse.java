package com.ticketbooking.catalog.venue;

import java.util.List;
import java.util.UUID;

public record VenueResponse(UUID id, String name, String city, String address, List<ScreenResponse> screens) {

    public record ScreenResponse(UUID id, String name, int seatCount) {
    }
}

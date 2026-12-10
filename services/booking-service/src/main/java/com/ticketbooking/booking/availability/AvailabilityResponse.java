package com.ticketbooking.booking.availability;

import java.util.List;
import java.util.UUID;

public record AvailabilityResponse(UUID showId, List<SeatAvailability> seats) {
}

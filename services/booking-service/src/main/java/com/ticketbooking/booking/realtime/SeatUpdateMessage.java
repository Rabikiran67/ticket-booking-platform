package com.ticketbooking.booking.realtime;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeatUpdateMessage(UUID showId, List<SeatChange> changes, Instant occurredAt) {
}

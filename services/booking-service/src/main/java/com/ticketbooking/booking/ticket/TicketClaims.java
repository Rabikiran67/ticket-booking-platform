package com.ticketbooking.booking.ticket;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record TicketClaims(UUID bookingId, UUID showId, List<String> seats, OffsetDateTime issuedAt) {
}

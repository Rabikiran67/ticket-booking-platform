package com.ticketbooking.booking.booking;

import java.time.OffsetDateTime;

public record ShowSnapshot(String eventTitle, String venueName, String screenName, OffsetDateTime showStartTime) {
}

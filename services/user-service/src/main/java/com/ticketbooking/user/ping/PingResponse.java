package com.ticketbooking.user.ping;

import java.time.Instant;

public record PingResponse(String service, String status, Instant timestamp) {
}

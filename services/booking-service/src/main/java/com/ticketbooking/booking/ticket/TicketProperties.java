package com.ticketbooking.booking.ticket;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ticket")
public record TicketProperties(String signingSecret) {

    public TicketProperties {
        if (signingSecret == null || signingSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("TICKET_SIGNING_SECRET must be at least 32 bytes");
        }
    }
}

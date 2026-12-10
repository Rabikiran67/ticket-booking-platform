package com.ticketbooking.booking.hold;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.hold")
public record HoldProperties(Duration ttl) {

    public HoldProperties {
        if (ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("HOLD_TTL must be a positive duration");
        }
    }
}

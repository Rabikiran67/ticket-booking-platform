package com.ticketbooking.payment.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.gateway.mock")
public record MockGatewayProperties(Duration minDelay, Duration maxDelay) {

    public MockGatewayProperties {
        if (minDelay == null || minDelay.isNegative()) {
            minDelay = Duration.ofSeconds(1);
        }
        if (maxDelay == null || maxDelay.compareTo(minDelay) < 0) {
            maxDelay = minDelay;
        }
    }
}

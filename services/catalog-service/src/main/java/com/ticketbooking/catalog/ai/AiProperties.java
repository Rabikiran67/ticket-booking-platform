package com.ticketbooking.catalog.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(Duration timeout, double minConfidence, int requestsPerMinute, Duration cacheTtl) {

    public AiProperties {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            timeout = Duration.ofSeconds(5);
        }
        if (minConfidence <= 0 || minConfidence > 1) {
            minConfidence = 0.4;
        }
        if (requestsPerMinute < 1) {
            requestsPerMinute = 10;
        }
        if (cacheTtl == null || cacheTtl.isNegative() || cacheTtl.isZero()) {
            cacheTtl = Duration.ofMinutes(10);
        }
    }
}

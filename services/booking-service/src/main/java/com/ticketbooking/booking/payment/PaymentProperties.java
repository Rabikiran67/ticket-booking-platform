package com.ticketbooking.booking.payment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payment")
public record PaymentProperties(String baseUrl, Duration ttl) {

    public PaymentProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("PAYMENT_BASE_URL is required");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("PAYMENT_TTL must be positive");
        }
    }
}

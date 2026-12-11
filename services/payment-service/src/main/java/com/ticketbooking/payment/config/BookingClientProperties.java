package com.ticketbooking.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.booking")
public record BookingClientProperties(String baseUrl, Retry retry) {

    public BookingClientProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("BOOKING_BASE_URL is required");
        }
        if (retry == null) {
            retry = new Retry(3, 200, 2, 2000);
        }
    }

    public record Retry(int maxRetries, long delayMs, double multiplier, long maxDelayMs) {
    }
}

package com.ticketbooking.payment.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.internal")
public record InternalApiProperties(String apiKey) {

    public InternalApiProperties {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("INTERNAL_API_KEY is required");
        }
    }
}

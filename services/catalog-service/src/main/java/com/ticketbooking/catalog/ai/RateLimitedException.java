package com.ticketbooking.catalog.ai;

public class RateLimitedException extends RuntimeException {

    private final long retryAfterSeconds;

    public RateLimitedException(long retryAfterSeconds) {
        super("Too many AI searches");
        this.retryAfterSeconds = Math.max(retryAfterSeconds, 1);
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}

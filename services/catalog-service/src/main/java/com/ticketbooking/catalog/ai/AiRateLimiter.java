package com.ticketbooking.catalog.ai;

import java.time.Duration;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixed window: one counter per subject per clock minute. INCR creates the key, EXPIRE arms it
 * on the first hit. The window resets on the minute, so a burst at :59 and another at :00 can
 * both pass. A sliding window would remember every timestamp. A token bucket refills smoothly.
 */
@Component
public class AiRateLimiter {

    private final StringRedisTemplate redis;
    private final AiProperties properties;

    public AiRateLimiter(StringRedisTemplate redis, AiProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public void acquire(String subject) {
        long epochSecond = Instant.now().getEpochSecond();
        long window = epochSecond / 60;
        String key = "ai:rate:" + subject + ":" + window;
        Long count = redis.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redis.expire(key, Duration.ofSeconds(60));
        }
        if (count != null && count > properties.requestsPerMinute()) {
            long retryAfter = 60 - (epochSecond % 60);
            throw new RateLimitedException(retryAfter);
        }
    }
}

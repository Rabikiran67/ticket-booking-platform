package com.ticketbooking.booking.realtime;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis deletes an expired hold key and does not tell us why. The notification can also be lost.
 * Availability is still read from Redis and the database on the next request.
 */
@Component
public class HoldExpiryListener implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(HoldExpiryListener.class);

    private final SeatUpdatePublisher publisher;
    private final StringRedisTemplate redis;

    public HoldExpiryListener(SeatUpdatePublisher publisher, StringRedisTemplate redis) {
        this.publisher = publisher;
        this.redis = redis;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String key = new String(message.getBody(), StandardCharsets.UTF_8);
        if (!key.startsWith("hold:") || key.startsWith("holdinfo:")) {
            return;
        }
        String[] parts = key.split(":");
        if (parts.length != 3) {
            return;
        }
        try {
            if (Boolean.TRUE.equals(redis.hasKey(key))) {
                return;
            }
            UUID showId = UUID.fromString(parts[1]);
            UUID seatId = UUID.fromString(parts[2]);
            publisher.available(showId, List.of(seatId));
        } catch (RuntimeException exception) {
            log.warn("Expired hold key {} was ignored", key, exception);
        }
    }
}

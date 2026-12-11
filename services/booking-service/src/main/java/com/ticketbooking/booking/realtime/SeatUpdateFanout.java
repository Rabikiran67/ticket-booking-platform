package com.ticketbooking.booking.realtime;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every instance publishes here, and every instance subscribes. The in-memory STOMP broker
 * only knows about browsers connected to this process.
 */
@Component
public class SeatUpdateFanout {

    public static final String CHANNEL = "seat-updates";

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public SeatUpdateFanout(StringRedisTemplate redis, JsonMapper jsonMapper) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void afterCommit(SeatChanged event) {
        redis.convertAndSend(CHANNEL, jsonMapper.writeValueAsString(event.message()));
    }
}

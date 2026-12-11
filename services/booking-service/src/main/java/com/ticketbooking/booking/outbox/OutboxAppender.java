package com.ticketbooking.booking.outbox;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OutboxAppender {

    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    public OutboxAppender(OutboxRepository outboxRepository, JsonMapper jsonMapper) {
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
    }

    public void append(
            UUID eventId,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String topic,
            UUID bookingId,
            Object event) {
        outboxRepository.save(new OutboxEvent(
                eventId,
                aggregateType,
                aggregateId,
                eventType,
                topic,
                bookingId.toString(),
                jsonMapper.writeValueAsString(event)));
    }
}

package com.ticketbooking.booking.outbox;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final EntityManager entityManager;
    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxRelay(
            EntityManager entityManager,
            OutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate) {
        this.entityManager = entityManager;
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Transactional
    public int publishBatch() {
        @SuppressWarnings("unchecked")
        List<Object> rows = entityManager.createNativeQuery("""
                SELECT id FROM outbox_events
                WHERE published_at IS NULL
                ORDER BY created_at
                FOR UPDATE SKIP LOCKED
                """)
                .setMaxResults(100)
                .getResultList();
        int published = 0;
        for (Object row : rows) {
            OutboxEvent event = outboxRepository.findById(toUuid(row)).orElseThrow();
            try {
                kafkaTemplate.send(event.getTopic(), event.getMessageKey(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
                event.markPublished();
                published++;
            } catch (Exception exception) {
                event.incrementAttempts();
                log.warn("Outbox event {} was not acknowledged", event.getId(), exception);
                // A later row in this batch can belong to the same booking. Publishing it
                // now would put a newer event on the partition before this one.
                break;
            }
        }
        return published;
    }

    private static UUID toUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(value.toString());
    }
}

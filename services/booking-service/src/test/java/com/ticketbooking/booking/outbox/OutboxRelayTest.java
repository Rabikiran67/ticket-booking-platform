package com.ticketbooking.booking.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock
    private EntityManager entityManager;

    @Mock
    private Query query;

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void aFailedSendStopsTheBatchBeforeALaterEvent() {
        UUID olderId = UUID.randomUUID();
        UUID newerId = UUID.randomUUID();
        OutboxEvent older = event(olderId);
        OutboxEvent newer = event(newerId);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setMaxResults(100)).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(olderId, newerId));
        when(outboxRepository.findById(olderId)).thenReturn(Optional.of(older));
        when(kafkaTemplate.send(any(), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        int published = new OutboxRelay(entityManager, outboxRepository, kafkaTemplate).publishBatch();

        assertThat(published).isZero();
        assertThat(older.getAttempts()).isEqualTo(1);
        assertThat(older.getPublishedAt()).isNull();
        assertThat(newer.getAttempts()).isZero();
        verify(kafkaTemplate, times(1)).send(any(), any(), any());
        verify(outboxRepository, never()).findById(newerId);
    }

    private static OutboxEvent event(UUID id) {
        return new OutboxEvent(id, "booking", id, "BookingConfirmed", "booking.events", id.toString(), "{}");
    }
}

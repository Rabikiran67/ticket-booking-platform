package com.ticketbooking.payment.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "processed_webhook_events")
public class ProcessedWebhookEvent {

    @Id
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    protected ProcessedWebhookEvent() {
    }

    public ProcessedWebhookEvent(String eventId) {
        this.eventId = eventId;
    }

    @PrePersist
    void onCreate() {
        receivedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public String getEventId() {
        return eventId;
    }
}

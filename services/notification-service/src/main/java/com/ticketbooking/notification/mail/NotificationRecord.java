package com.ticketbooking.notification.mail;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class NotificationRecord {

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(nullable = false, length = 80)
    private String type;

    @Column(nullable = false, length = 255)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "sent_at")
    private OffsetDateTime sentAt;

    protected NotificationRecord() {
    }

    public static NotificationRecord sent(UUID eventId, UUID bookingId, String type, String recipient) {
        NotificationRecord row = new NotificationRecord();
        row.id = UUID.randomUUID();
        row.eventId = eventId;
        row.bookingId = bookingId;
        row.type = type;
        row.recipient = recipient;
        row.status = NotificationStatus.SENT;
        row.attempts = 1;
        row.sentAt = OffsetDateTime.now(ZoneOffset.UTC);
        return row;
    }
}

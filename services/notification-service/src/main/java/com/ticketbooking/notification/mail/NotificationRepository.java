package com.ticketbooking.notification.mail;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<NotificationRecord, UUID> {

    boolean existsByEventId(UUID eventId);
}

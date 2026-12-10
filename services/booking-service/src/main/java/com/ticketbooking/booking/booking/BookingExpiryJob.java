package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.realtime.SeatUpdatePublisher;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingExpiryJob {

    private final EntityManager entityManager;
    private final BookingRepository bookingRepository;
    private final BookingEvents bookingEvents;
    private final SeatUpdatePublisher seatUpdates;
    private volatile Runnable afterLock;

    public BookingExpiryJob(
            EntityManager entityManager,
            BookingRepository bookingRepository,
            BookingEvents bookingEvents,
            SeatUpdatePublisher seatUpdates) {
        this.entityManager = entityManager;
        this.bookingRepository = bookingRepository;
        this.bookingEvents = bookingEvents;
        this.seatUpdates = seatUpdates;
    }

    public void pauseAfterLockForTest(Runnable afterLock) {
        this.afterLock = afterLock;
    }

    @Transactional
    public List<UUID> expireBatch() {
        @SuppressWarnings("unchecked")
        List<Object> rows = entityManager.createNativeQuery("""
                SELECT id FROM bookings
                WHERE status = 'PENDING_PAYMENT'
                  AND expires_at IS NOT NULL
                  AND expires_at <= now()
                ORDER BY expires_at
                FOR UPDATE SKIP LOCKED
                """)
                .setMaxResults(20)
                .getResultList();
        List<UUID> ids = rows.stream().map(BookingExpiryJob::toUuid).toList();
        Runnable hook = afterLock;
        if (!ids.isEmpty() && hook != null) {
            hook.run();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        for (UUID id : ids) {
            bookingRepository.findWithSeatsById(id).ifPresent(booking -> {
                if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
                    return;
                }
                booking.expire();
                booking.getSeats().forEach(seat -> seat.release(now));
                bookingEvents.expired(booking);
                seatUpdates.available(
                        booking.getShowId(),
                        booking.getSeats().stream().map(seat -> seat.getId().getSeatId()).toList());
            });
        }
        return ids;
    }

    private static UUID toUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(value.toString());
    }
}

package com.ticketbooking.booking.realtime;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
public class SeatUpdatePublisher {

    static final String HELD = "HELD";
    static final String AVAILABLE = "AVAILABLE";
    static final String BOOKED = "BOOKED";

    private final ApplicationEventPublisher events;

    public SeatUpdatePublisher(ApplicationEventPublisher events) {
        this.events = events;
    }

    public void held(UUID showId, List<UUID> seatIds) {
        publish(showId, seatIds, HELD);
    }

    public void available(UUID showId, List<UUID> seatIds) {
        publish(showId, seatIds, AVAILABLE);
    }

    public void booked(UUID showId, List<UUID> seatIds) {
        publish(showId, seatIds, BOOKED);
    }

    public void changes(UUID showId, List<SeatChange> changes) {
        if (changes == null || changes.isEmpty()) {
            return;
        }
        events.publishEvent(new SeatChanged(new SeatUpdateMessage(showId, List.copyOf(changes), Instant.now())));
    }

    private void publish(UUID showId, List<UUID> seatIds, String status) {
        if (seatIds == null || seatIds.isEmpty()) {
            return;
        }
        changes(showId, seatIds.stream().map(seatId -> new SeatChange(seatId, status)).toList());
    }
}

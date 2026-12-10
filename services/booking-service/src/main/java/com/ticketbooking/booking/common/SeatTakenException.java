package com.ticketbooking.booking.common;

import java.util.List;
import java.util.UUID;

public class SeatTakenException extends RuntimeException {

    private final List<UUID> takenSeatIds;

    public SeatTakenException(String message, List<UUID> takenSeatIds) {
        super(message);
        this.takenSeatIds = List.copyOf(takenSeatIds);
    }

    public List<UUID> takenSeatIds() {
        return takenSeatIds;
    }
}

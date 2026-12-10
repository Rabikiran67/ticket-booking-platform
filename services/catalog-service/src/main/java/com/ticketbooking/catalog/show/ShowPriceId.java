package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.venue.SeatType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.UUID;

@Embeddable
public class ShowPriceId implements Serializable {

    @Column(name = "show_id")
    private UUID showId;

    @Enumerated(EnumType.STRING)
    @Column(name = "seat_type", length = 20)
    private SeatType seatType;

    protected ShowPriceId() {
    }

    public ShowPriceId(UUID showId, SeatType seatType) {
        this.showId = showId;
        this.seatType = seatType;
    }

    public UUID getShowId() {
        return showId;
    }

    public SeatType getSeatType() {
        return seatType;
    }
}

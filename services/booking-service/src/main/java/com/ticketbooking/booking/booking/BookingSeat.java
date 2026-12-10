package com.ticketbooking.booking.booking;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "booking_seats")
public class BookingSeat {

    @EmbeddedId
    private BookingSeatId id;

    @MapsId("bookingId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Column(name = "seat_label", nullable = false, length = 16)
    private String seatLabel;

    @Column(name = "seat_type", nullable = false, length = 20)
    private String seatType;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "released_at")
    private OffsetDateTime releasedAt;

    protected BookingSeat() {
    }

    public BookingSeat(Booking booking, UUID showId, UUID seatId, String seatLabel, String seatType, BigDecimal price) {
        this.id = new BookingSeatId(booking.getId(), seatId);
        this.booking = booking;
        this.showId = showId;
        this.seatLabel = seatLabel;
        this.seatType = seatType;
        this.price = price;
    }

    public void release(OffsetDateTime when) {
        this.releasedAt = when;
    }

    public BookingSeatId getId() {
        return id;
    }

    public UUID getShowId() {
        return showId;
    }

    public String getSeatLabel() {
        return seatLabel;
    }

    public String getSeatType() {
        return seatType;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public OffsetDateTime getReleasedAt() {
        return releasedAt;
    }
}

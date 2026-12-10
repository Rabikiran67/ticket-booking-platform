package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.venue.SeatType;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "show_prices")
public class ShowPrice {

    @EmbeddedId
    private ShowPriceId id;

    @MapsId("showId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "show_id")
    private Show show;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    protected ShowPrice() {
    }

    public ShowPrice(Show show, SeatType seatType, BigDecimal price) {
        this.id = new ShowPriceId(show.getId(), seatType);
        this.show = show;
        this.price = price;
    }

    public SeatType getSeatType() {
        return id.getSeatType();
    }

    public BigDecimal getPrice() {
        return price;
    }
}

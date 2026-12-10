package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.event.Event;
import com.ticketbooking.catalog.venue.Screen;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "shows")
public class Show {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "screen_id", nullable = false)
    private Screen screen;

    @Column(name = "start_time", nullable = false)
    private OffsetDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private OffsetDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShowStatus status;

    @OneToMany(mappedBy = "show", fetch = FetchType.LAZY)
    private List<ShowPrice> prices = new ArrayList<>();

    protected Show() {
    }

    public Show(Event event, Screen screen, OffsetDateTime startTime, OffsetDateTime endTime) {
        this.event = event;
        this.screen = screen;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = ShowStatus.SCHEDULED;
        this.id = UUID.randomUUID();
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public void cancel() {
        this.status = ShowStatus.CANCELLED;
    }

    public void addPrice(ShowPrice price) {
        prices.add(price);
    }

    public UUID getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public Screen getScreen() {
        return screen;
    }

    public OffsetDateTime getStartTime() {
        return startTime;
    }

    public OffsetDateTime getEndTime() {
        return endTime;
    }

    public ShowStatus getStatus() {
        return status;
    }

    public List<ShowPrice> getPrices() {
        return prices;
    }
}

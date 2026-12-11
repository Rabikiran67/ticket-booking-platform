package com.ticketbooking.booking.booking;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "show_id", nullable = false)
    private UUID showId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "idempotency_key", nullable = false)
    private UUID idempotencyKey;

    @Column(name = "expires_at")
    private OffsetDateTime expiresAt;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "user_email", nullable = false, length = 255)
    private String userEmail;

    @Column(name = "event_title", nullable = false, length = 200)
    private String eventTitle;

    @Column(name = "venue_name", nullable = false, length = 200)
    private String venueName;

    @Column(name = "screen_name", nullable = false, length = 200)
    private String screenName;

    @Column(name = "show_start_time", nullable = false)
    private OffsetDateTime showStartTime;

    @Column(name = "ticket_token")
    private String ticketToken;

    @Column(name = "checked_in_at")
    private OffsetDateTime checkedInAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingSeat> seats = new ArrayList<>();

    protected Booking() {
    }

    public Booking(
            UUID userId,
            String userEmail,
            UUID showId,
            BigDecimal totalAmount,
            UUID idempotencyKey,
            OffsetDateTime expiresAt,
            ShowSnapshot show) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.userEmail = userEmail;
        this.showId = showId;
        this.totalAmount = totalAmount;
        this.idempotencyKey = idempotencyKey;
        this.expiresAt = expiresAt;
        this.eventTitle = show.eventTitle();
        this.venueName = show.venueName();
        this.screenName = show.screenName();
        this.showStartTime = show.showStartTime();
        this.status = BookingStatus.PENDING_PAYMENT;
    }

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void addSeat(BookingSeat seat) {
        seats.add(seat);
    }

    public void cancel() {
        this.status = BookingStatus.CANCELLED;
    }

    public void confirmPayment(UUID paymentId) {
        this.status = BookingStatus.CONFIRMED;
        this.paymentId = paymentId;
    }

    public void expire() {
        this.status = BookingStatus.EXPIRED;
    }

    public void attachPayment(UUID paymentId) {
        this.paymentId = paymentId;
    }

    public void issueTicket(String ticketToken) {
        this.ticketToken = ticketToken;
    }

    public void checkIn(OffsetDateTime when) {
        this.checkedInAt = when;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getShowId() {
        return showId;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public OffsetDateTime getExpiresAt() {
        return expiresAt;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public String getEventTitle() {
        return eventTitle;
    }

    public String getVenueName() {
        return venueName;
    }

    public String getScreenName() {
        return screenName;
    }

    public OffsetDateTime getShowStartTime() {
        return showStartTime;
    }

    public String getTicketToken() {
        return ticketToken;
    }

    public OffsetDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public List<BookingSeat> getSeats() {
        return seats;
    }
}

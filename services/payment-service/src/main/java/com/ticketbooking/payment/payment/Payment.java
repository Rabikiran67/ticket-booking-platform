package com.ticketbooking.payment.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private UUID bookingId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "gateway_order_id", nullable = false, unique = true, length = 64)
    private String gatewayOrderId;

    @Column(name = "gateway_payment_id", length = 64)
    private String gatewayPaymentId;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "booking_notified", nullable = false)
    private boolean bookingNotified;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Payment() {
    }

    public Payment(UUID bookingId, UUID userId, long amountMinor, String currency) {
        this.id = UUID.randomUUID();
        this.bookingId = bookingId;
        this.userId = userId;
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.status = PaymentStatus.CREATED;
        this.bookingNotified = false;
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

    public void assignGatewayOrder(String gatewayOrderId) {
        this.gatewayOrderId = gatewayOrderId;
    }

    public boolean markSucceeded(String gatewayPaymentId) {
        if (status != PaymentStatus.CREATED) {
            return false;
        }
        this.status = PaymentStatus.SUCCEEDED;
        this.gatewayPaymentId = gatewayPaymentId;
        this.bookingNotified = false;
        return true;
    }

    public boolean markFailed(String reason) {
        if (status != PaymentStatus.CREATED) {
            return false;
        }
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason;
        this.bookingNotified = false;
        return true;
    }

    public boolean markRefundPending() {
        if (status != PaymentStatus.SUCCEEDED) {
            return false;
        }
        this.status = PaymentStatus.REFUND_PENDING;
        return true;
    }

    public boolean markRefunded() {
        if (status != PaymentStatus.REFUND_PENDING) {
            return false;
        }
        this.status = PaymentStatus.REFUNDED;
        return true;
    }

    public void markBookingNotified() {
        this.bookingNotified = true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getUserId() {
        return userId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getGatewayOrderId() {
        return gatewayOrderId;
    }

    public String getGatewayPaymentId() {
        return gatewayPaymentId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public boolean isBookingNotified() {
        return bookingNotified;
    }
}

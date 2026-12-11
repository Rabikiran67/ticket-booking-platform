package com.ticketbooking.payment.refund;

import com.ticketbooking.payment.payment.Payment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "refunds")
public class Refund {

    public enum Status {
        PENDING,
        SUCCEEDED
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "gateway_refund_id", length = 64)
    private String gatewayRefundId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    protected Refund() {
    }

    public Refund(Payment payment, long amountMinor) {
        this.id = UUID.randomUUID();
        this.payment = payment;
        this.amountMinor = amountMinor;
        this.status = Status.PENDING;
        this.gatewayRefundId = "rfnd_" + UUID.randomUUID().toString().replace("-", "");
    }

    @PrePersist
    void onCreate() {
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void succeed() {
        this.status = Status.SUCCEEDED;
    }

    public UUID getId() {
        return id;
    }

    public Payment getPayment() {
        return payment;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public Status getStatus() {
        return status;
    }

    public String getGatewayRefundId() {
        return gatewayRefundId;
    }
}

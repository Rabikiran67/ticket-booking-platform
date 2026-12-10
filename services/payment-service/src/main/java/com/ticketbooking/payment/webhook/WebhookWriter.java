package com.ticketbooking.payment.webhook;

import com.ticketbooking.events.PaymentFailed;
import com.ticketbooking.events.PaymentSucceeded;
import com.ticketbooking.events.RefundSucceeded;
import com.ticketbooking.payment.common.DuplicateWebhookException;
import com.ticketbooking.payment.common.NotFoundException;
import com.ticketbooking.payment.kafka.KafkaTopics;
import com.ticketbooking.payment.outbox.OutboxAppender;
import com.ticketbooking.payment.payment.Payment;
import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.payment.PaymentStatus;
import com.ticketbooking.payment.refund.RefundRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookWriter {

    private final ProcessedWebhookEventRepository events;
    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final OutboxAppender outboxAppender;

    public WebhookWriter(
            ProcessedWebhookEventRepository events,
            PaymentRepository payments,
            RefundRepository refunds,
            OutboxAppender outboxAppender) {
        this.events = events;
        this.payments = payments;
        this.refunds = refunds;
        this.outboxAppender = outboxAppender;
    }

    @Transactional
    public void apply(WebhookPayload payload) {
        try {
            events.saveAndFlush(new ProcessedWebhookEvent(payload.eventId()));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateWebhookException();
        }
        Payment payment = payments.findByGatewayOrderId(payload.gatewayOrderId())
                .orElseThrow(() -> new NotFoundException("Payment not found"));
        boolean changed = switch (payload.type()) {
            case "payment.succeeded" -> payment.markSucceeded(payload.gatewayPaymentId());
            case "payment.failed" -> payment.markFailed("Payment was declined");
            case "refund.succeeded" -> refunded(payment);
            default -> false;
        };
        if (!changed) {
            return;
        }
        payments.saveAndFlush(payment);
        append(payment);
    }

    private boolean refunded(Payment payment) {
        if (!payment.markRefunded()) {
            return false;
        }
        refunds.findFirstByPayment_IdOrderByCreatedAtDesc(payment.getId()).ifPresent(refund -> {
            refund.succeed();
            refunds.save(refund);
        });
        return true;
    }

    private void append(Payment payment) {
        String currency = payment.getCurrency() == null ? "INR" : payment.getCurrency().trim();
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            PaymentSucceeded event = PaymentSucceeded.of(
                    payment.getId(), payment.getBookingId(), payment.getAmountMinor(), currency);
            outboxAppender.append(event.eventId(), "Payment", payment.getId(), event.eventType(),
                    KafkaTopics.PAYMENT_EVENTS, payment.getBookingId(), event);
            return;
        }
        if (payment.getStatus() == PaymentStatus.FAILED) {
            PaymentFailed event = PaymentFailed.of(
                    payment.getId(), payment.getBookingId(), payment.getAmountMinor(), currency);
            outboxAppender.append(event.eventId(), "Payment", payment.getId(), event.eventType(),
                    KafkaTopics.PAYMENT_EVENTS, payment.getBookingId(), event);
            return;
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            RefundSucceeded event = RefundSucceeded.of(
                    payment.getId(), payment.getBookingId(), payment.getAmountMinor(), currency);
            outboxAppender.append(event.eventId(), "Payment", payment.getId(), event.eventType(),
                    KafkaTopics.PAYMENT_EVENTS, payment.getBookingId(), event);
        }
    }
}

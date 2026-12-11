package com.ticketbooking.payment.webhook;

import com.ticketbooking.payment.common.DuplicateWebhookException;
import com.ticketbooking.payment.common.NotFoundException;
import com.ticketbooking.payment.payment.Payment;
import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.payment.PaymentStatus;
import com.ticketbooking.payment.refund.Refund;
import com.ticketbooking.payment.refund.RefundRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WebhookWriter {

    private final ProcessedWebhookEventRepository events;
    private final PaymentRepository payments;
    private final RefundRepository refunds;

    public WebhookWriter(
            ProcessedWebhookEventRepository events,
            PaymentRepository payments,
            RefundRepository refunds) {
        this.events = events;
        this.payments = payments;
        this.refunds = refunds;
    }

    @Transactional
    public boolean apply(WebhookPayload payload) {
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
        if (changed) {
            payments.saveAndFlush(payment);
        }
        return changed && (payment.getStatus() == PaymentStatus.SUCCEEDED || payment.getStatus() == PaymentStatus.FAILED);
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
}

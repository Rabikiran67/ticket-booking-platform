package com.ticketbooking.payment.refund;

import com.ticketbooking.payment.common.ConflictException;
import com.ticketbooking.payment.common.NotFoundException;
import com.ticketbooking.payment.gateway.PaymentGateway;
import com.ticketbooking.payment.payment.Payment;
import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.payment.PaymentResponses.RefundResult;
import com.ticketbooking.payment.payment.PaymentStatus;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundService {

    private final RefundWriter refundWriter;
    private final PaymentGateway paymentGateway;

    public RefundService(RefundWriter refundWriter, PaymentGateway paymentGateway) {
        this.refundWriter = refundWriter;
        this.paymentGateway = paymentGateway;
    }

    public RefundResult refund(UUID paymentId) {
        RefundStart start = refundWriter.begin(paymentId);
        if (start.fresh()) {
            paymentGateway.requestRefund(start.gatewayOrderId(), start.gatewayPaymentId(), start.amountMinor());
        }
        return new RefundResult(start.refundId(), paymentId, start.paymentStatus());
    }

    public record RefundStart(
            UUID refundId,
            String gatewayOrderId,
            String gatewayPaymentId,
            long amountMinor,
            String paymentStatus,
            boolean fresh) {
    }

    @Service
    static class RefundWriter {

        private final PaymentRepository payments;
        private final RefundRepository refunds;

        RefundWriter(PaymentRepository payments, RefundRepository refunds) {
            this.payments = payments;
            this.refunds = refunds;
        }

        @Transactional
        RefundStart begin(UUID paymentId) {
            Payment payment = payments.findById(paymentId)
                    .orElseThrow(() -> new NotFoundException("Payment not found"));
            if (payment.getStatus() == PaymentStatus.REFUNDED || payment.getStatus() == PaymentStatus.REFUND_PENDING) {
                Refund existing = refunds.findFirstByPayment_IdOrderByCreatedAtDesc(paymentId)
                        .orElseThrow(() -> new ConflictException("Refund is missing"));
                return new RefundStart(
                        existing.getId(),
                        payment.getGatewayOrderId(),
                        payment.getGatewayPaymentId(),
                        existing.getAmountMinor(),
                        payment.getStatus().name(),
                        false);
            }
            if (payment.getStatus() != PaymentStatus.SUCCEEDED || payment.getGatewayPaymentId() == null) {
                throw new ConflictException("Payment cannot be refunded");
            }
            payment.markRefundPending();
            Refund refund = new Refund(payment, payment.getAmountMinor());
            payments.saveAndFlush(payment);
            refunds.saveAndFlush(refund);
            return new RefundStart(
                    refund.getId(),
                    payment.getGatewayOrderId(),
                    payment.getGatewayPaymentId(),
                    refund.getAmountMinor(),
                    payment.getStatus().name(),
                    true);
        }
    }
}

package com.ticketbooking.payment.payment;

import java.util.UUID;

public final class PaymentResponses {

    private PaymentResponses() {
    }

    public record PaymentCreated(
            UUID paymentId,
            String gatewayOrderId,
            String checkoutUrl,
            String status) {
    }

    public record PaymentDetails(
            UUID id,
            UUID bookingId,
            String status,
            long amountMinor,
            String currency,
            String gatewayOrderId,
            String failureReason) {

        public static PaymentDetails from(Payment payment) {
            return new PaymentDetails(
                    payment.getId(),
                    payment.getBookingId(),
                    payment.getStatus().name(),
                    payment.getAmountMinor(),
                    payment.getCurrency(),
                    payment.getGatewayOrderId(),
                    payment.getFailureReason());
        }
    }

    public record RefundResult(UUID refundId, UUID paymentId, String status) {
    }
}

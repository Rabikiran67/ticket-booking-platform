package com.ticketbooking.payment.webhook;

public record WebhookPayload(
        String eventId,
        String type,
        String gatewayOrderId,
        String gatewayPaymentId,
        long amountMinor) {
}

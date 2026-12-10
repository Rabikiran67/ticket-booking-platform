package com.ticketbooking.payment.common;

public class DuplicateWebhookException extends RuntimeException {

    public DuplicateWebhookException() {
        super("Webhook event already processed");
    }
}

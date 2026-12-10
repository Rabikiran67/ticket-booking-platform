package com.ticketbooking.payment.webhook;

public class UnauthorizedWebhookException extends RuntimeException {

    public UnauthorizedWebhookException() {
        super("Invalid webhook signature");
    }
}

package com.ticketbooking.payment.gateway;

import java.util.UUID;

/**
 * The only type the rest of the service knows. MockPaymentGateway is the default.
 * A later RazorpayTestGateway can implement these two operations and be selected
 * with app.gateway.provider, without changing payments, webhooks, or booking-service.
 */
public interface PaymentGateway {

    GatewayOrder createOrder(UUID paymentId, long amountMinor, String currency);

    void requestRefund(String gatewayOrderId, String gatewayPaymentId, long amountMinor);

    String checkoutUrl(String gatewayOrderId);
}

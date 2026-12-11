package com.ticketbooking.booking.payment;

import java.util.UUID;

public record PaymentOrder(UUID paymentId, String gatewayOrderId, String checkoutUrl, String status) {
}

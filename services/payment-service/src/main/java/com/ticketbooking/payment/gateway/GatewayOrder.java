package com.ticketbooking.payment.gateway;

public record GatewayOrder(String gatewayOrderId, String checkoutUrl) {
}

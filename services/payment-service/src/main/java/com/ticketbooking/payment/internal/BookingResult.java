package com.ticketbooking.payment.internal;

import java.util.UUID;

public record BookingResult(UUID paymentId, String status) {
}

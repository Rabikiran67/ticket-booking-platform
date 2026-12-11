package com.ticketbooking.booking.booking;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PaymentResultRequest(@NotNull UUID paymentId, @NotBlank String status) {
}

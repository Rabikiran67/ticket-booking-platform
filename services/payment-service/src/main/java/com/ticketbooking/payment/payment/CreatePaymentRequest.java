package com.ticketbooking.payment.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreatePaymentRequest(
        @NotNull UUID bookingId,
        @NotNull UUID userId,
        @PositiveOrZero long amountMinor,
        @NotBlank @Size(min = 3, max = 3) String currency) {
}

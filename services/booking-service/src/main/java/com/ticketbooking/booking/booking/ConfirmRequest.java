package com.ticketbooking.booking.booking;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ConfirmRequest(@NotNull UUID holdId) {
}

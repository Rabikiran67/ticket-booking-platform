package com.ticketbooking.booking.hold;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record HoldRequest(@NotNull @Size(min = 1, max = 10) List<@NotNull UUID> seatIds) {
}

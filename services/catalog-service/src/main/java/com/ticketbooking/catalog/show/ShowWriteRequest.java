package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.venue.SeatType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ShowWriteRequest(
        @NotNull UUID eventId,
        @NotNull UUID screenId,
        @NotNull OffsetDateTime startTime,
        @NotNull OffsetDateTime endTime,
        @NotEmpty @Valid List<PriceRequest> prices) {

    public record PriceRequest(@NotNull SeatType seatType, @NotNull @DecimalMin("0.00") BigDecimal price) {
    }
}

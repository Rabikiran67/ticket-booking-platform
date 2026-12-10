package com.ticketbooking.catalog.venue;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record VenueWriteRequest(
        @NotBlank @Size(max = 150) String name,
        @NotBlank @Size(max = 80) String city,
        @NotBlank @Size(max = 255) String address,
        @NotEmpty @Valid List<ScreenPlan> screens) {

    public record ScreenPlan(
            @NotBlank @Size(max = 80) String name,
            @Min(1) @Max(26) int rows,
            @Min(1) @Max(40) int seatsPerRow,
            List<@NotBlank @Size(max = 4) String> premiumRows,
            List<@NotBlank @Size(max = 4) String> reclinerRows) {
    }
}

package com.ticketbooking.catalog.event;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record EventWriteRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 2000) String description,
        @NotNull EventCategory category,
        @NotBlank @Size(max = 40) String language,
        @Min(1) @Max(600) int durationMinutes,
        @NotBlank @Size(max = 10) String ageRating,
        LocalDate releaseDate,
        @Size(max = 500) String posterUrl) {
}

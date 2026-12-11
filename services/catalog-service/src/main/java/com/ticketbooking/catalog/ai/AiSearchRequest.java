package com.ticketbooking.catalog.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiSearchRequest(@NotBlank @Size(min = 3, max = 200) String query) {}

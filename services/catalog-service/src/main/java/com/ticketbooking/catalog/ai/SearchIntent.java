package com.ticketbooking.catalog.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Filters the model claims to have read out of one sentence. Catalog search, not the model,
 * decides which events exist.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchIntent(
        String city,
        List<String> categories,
        LocalDate dateFrom,
        LocalDate dateTo,
        BigDecimal maxPrice,
        String language,
        String text,
        double confidence) {

    public SearchIntent {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }
}

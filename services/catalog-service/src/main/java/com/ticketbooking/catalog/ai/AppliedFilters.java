package com.ticketbooking.catalog.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The filters that actually ran. The browser can drop one and search again without the model. */
public record AppliedFilters(
        String city,
        List<String> categories,
        LocalDate dateFrom,
        LocalDate dateTo,
        BigDecimal maxPrice,
        String language,
        String text) {

    public AppliedFilters {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }
}

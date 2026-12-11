package com.ticketbooking.catalog.event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record EventSearch(
        String city,
        EventCategory category,
        LocalDate date,
        LocalDate dateFrom,
        LocalDate dateTo,
        BigDecimal maxPrice,
        String language,
        String q,
        List<EventCategory> categories) {

    public EventSearch {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }

    public static EventSearch of(String city, EventCategory category, LocalDate date, String q) {
        return new EventSearch(city, category, date, null, null, null, null, q, List.of());
    }
}

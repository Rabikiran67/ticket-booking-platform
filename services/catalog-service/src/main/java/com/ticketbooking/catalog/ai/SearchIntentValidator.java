package com.ticketbooking.catalog.ai;

import com.ticketbooking.catalog.event.EventCategory;
import com.ticketbooking.catalog.event.EventSearch;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * The model output is untrusted text that happens to look like filters. This class throws away
 * anything that is not a real city, a real category, a sane date, or a sane price.
 */
@Component
public class SearchIntentValidator {

    static final int MAX_DAYS_AHEAD = 60;
    static final BigDecimal MIN_PRICE = BigDecimal.ONE;
    static final BigDecimal MAX_PRICE = new BigDecimal("100000");
    static final int MAX_TEXT = 100;

    public ValidatedSearch clean(SearchIntent raw, List<String> knownCities, LocalDate today) {
        List<String> warnings = new ArrayList<>();
        String city = knownCity(raw.city(), knownCities, warnings);
        List<EventCategory> categories = knownCategories(raw.categories(), warnings);
        LocalDate from = clampDate(raw.dateFrom(), today, warnings);
        LocalDate to = clampDate(raw.dateTo(), today, warnings);
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate earlier = to;
            to = from;
            from = earlier;
            warnings.add("The date range was turned around so it runs forward");
        }
        BigDecimal price = knownPrice(raw.maxPrice(), warnings);
        String language = blankToNull(raw.language());
        String text = plainText(raw.text());
        double confidence = raw.confidence();
        if (confidence < 0) {
            confidence = 0;
        }
        if (confidence > 1) {
            confidence = 1;
        }
        SearchIntent intent = new SearchIntent(
                city,
                categories.stream().map(EventCategory::name).toList(),
                from,
                to,
                price,
                language,
                text,
                confidence);
        EventSearch filters = new EventSearch(city, null, null, from, to, price, language, text, categories);
        return new ValidatedSearch(intent, filters, List.copyOf(warnings));
    }

    private String knownCity(String city, List<String> knownCities, List<String> warnings) {
        if (city == null || city.isBlank()) {
            return null;
        }
        for (String known : knownCities) {
            if (known.equalsIgnoreCase(city.trim())) {
                return known;
            }
        }
        warnings.add("We don't have shows in " + city.trim() + " yet");
        return null;
    }

    private List<EventCategory> knownCategories(List<String> categories, List<String> warnings) {
        List<EventCategory> accepted = new ArrayList<>();
        for (String raw : categories) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            try {
                EventCategory category = EventCategory.valueOf(raw.trim().toUpperCase(Locale.ROOT));
                if (!accepted.contains(category)) {
                    accepted.add(category);
                }
            } catch (IllegalArgumentException ex) {
                warnings.add("Ignored unknown category " + raw.trim());
            }
        }
        return accepted;
    }

    private LocalDate clampDate(LocalDate date, LocalDate today, List<String> warnings) {
        if (date == null) {
            return null;
        }
        LocalDate latest = today.plusDays(MAX_DAYS_AHEAD);
        if (date.isBefore(today)) {
            warnings.add("Dates before today were moved to today");
            return today;
        }
        if (date.isAfter(latest)) {
            warnings.add("Dates were kept inside the next " + MAX_DAYS_AHEAD + " days");
            return latest;
        }
        return date;
    }

    private BigDecimal knownPrice(BigDecimal price, List<String> warnings) {
        if (price == null) {
            return null;
        }
        if (price.compareTo(MIN_PRICE) < 0 || price.compareTo(MAX_PRICE) > 0) {
            warnings.add("The price limit was ignored because it is outside 1 to 100000");
            return null;
        }
        return price;
    }

    private String plainText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.length() <= MAX_TEXT) {
            return trimmed;
        }
        return trimmed.substring(0, MAX_TEXT);
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

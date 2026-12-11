package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.show.Show;
import com.ticketbooking.catalog.show.ShowPrice;
import com.ticketbooking.catalog.show.ShowStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;

public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> search(String city, EventCategory category, LocalDate date, String q) {
        return search(EventSearch.of(city, category, date, q));
    }

    public static Specification<Event> search(EventSearch criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (criteria.q() != null && !criteria.q().isBlank()) {
                String pattern = "%" + criteria.q().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern));
            }
            Set<EventCategory> categories = new LinkedHashSet<>();
            if (criteria.category() != null) {
                categories.add(criteria.category());
            }
            categories.addAll(criteria.categories());
            if (categories.size() == 1) {
                predicates.add(cb.equal(root.get("category"), categories.iterator().next()));
            } else if (categories.size() > 1) {
                predicates.add(root.get("category").in(categories));
            }
            if (criteria.language() != null && !criteria.language().isBlank()) {
                predicates.add(cb.equal(
                        cb.lower(root.get("language")), criteria.language().trim().toLowerCase(Locale.ROOT)));
            }
            boolean limitToShows = hasText(criteria.city())
                    || criteria.date() != null
                    || criteria.dateFrom() != null
                    || criteria.dateTo() != null
                    || criteria.maxPrice() != null;
            if (limitToShows) {
                Subquery<Integer> shows = query.subquery(Integer.class);
                Root<Show> show = shows.from(Show.class);
                List<Predicate> showPredicates = new ArrayList<>();
                showPredicates.add(cb.equal(show.get("event"), root));
                showPredicates.add(cb.equal(show.get("status"), ShowStatus.SCHEDULED));
                showPredicates.add(cb.greaterThan(show.get("startTime"), OffsetDateTime.now(ZoneOffset.UTC)));
                if (hasText(criteria.city())) {
                    showPredicates.add(cb.equal(
                            cb.lower(show.get("screen").get("venue").get("city")),
                            criteria.city().trim().toLowerCase(Locale.ROOT)));
                }
                if (criteria.date() != null) {
                    OffsetDateTime dayStart = criteria.date().atStartOfDay().atOffset(ZoneOffset.UTC);
                    showPredicates.add(cb.greaterThanOrEqualTo(show.get("startTime"), dayStart));
                    showPredicates.add(cb.lessThan(show.get("startTime"), dayStart.plusDays(1)));
                }
                if (criteria.dateFrom() != null) {
                    showPredicates.add(cb.greaterThanOrEqualTo(
                            show.get("startTime"), criteria.dateFrom().atStartOfDay().atOffset(ZoneOffset.UTC)));
                }
                if (criteria.dateTo() != null) {
                    OffsetDateTime end = criteria.dateTo().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
                    showPredicates.add(cb.lessThan(show.get("startTime"), end));
                }
                if (criteria.maxPrice() != null) {
                    Subquery<Integer> cheap = query.subquery(Integer.class);
                    Root<ShowPrice> price = cheap.from(ShowPrice.class);
                    cheap.select(cb.literal(1)).where(
                            cb.equal(price.get("show"), show),
                            cb.lessThanOrEqualTo(price.get("price"), criteria.maxPrice()));
                    showPredicates.add(cb.exists(cheap));
                }
                shows.select(cb.literal(1)).where(showPredicates.toArray(Predicate[]::new));
                predicates.add(cb.exists(shows));
            }
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                query.distinct(true);
            }
            if (predicates.isEmpty()) {
                return cb.conjunction();
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

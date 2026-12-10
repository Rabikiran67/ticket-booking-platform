package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.show.Show;
import com.ticketbooking.catalog.show.ShowStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class EventSpecifications {

    private EventSpecifications() {
    }

    public static Specification<Event> search(String city, EventCategory category, LocalDate date, String q) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            boolean limitToShows = (city != null && !city.isBlank()) || date != null;
            if (limitToShows) {
                Subquery<Integer> shows = query.subquery(Integer.class);
                Root<Show> show = shows.from(Show.class);
                List<Predicate> showPredicates = new ArrayList<>();
                showPredicates.add(cb.equal(show.get("event"), root));
                showPredicates.add(cb.equal(show.get("status"), ShowStatus.SCHEDULED));
                showPredicates.add(cb.greaterThan(show.get("startTime"), OffsetDateTime.now(ZoneOffset.UTC)));
                if (city != null && !city.isBlank()) {
                    showPredicates.add(cb.equal(
                            cb.lower(show.get("screen").get("venue").get("city")),
                            city.trim().toLowerCase(Locale.ROOT)));
                }
                if (date != null) {
                    OffsetDateTime dayStart = date.atStartOfDay().atOffset(ZoneOffset.UTC);
                    showPredicates.add(cb.greaterThanOrEqualTo(show.get("startTime"), dayStart));
                    showPredicates.add(cb.lessThan(show.get("startTime"), dayStart.plusDays(1)));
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
}

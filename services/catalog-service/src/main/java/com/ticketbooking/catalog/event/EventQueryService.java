package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.common.NotFoundException;
import com.ticketbooking.catalog.common.PageResponse;
import com.ticketbooking.catalog.event.EventResponses.EventDetails;
import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventQueryService {

    private final EventRepository eventRepository;

    public EventQueryService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<EventSummary> search(EventSearch criteria, Pageable pageable) {
        return PageResponse.from(eventRepository
                .findAll(EventSpecifications.search(criteria), pageable)
                .map(EventSummary::from));
    }

    public PageResponse<EventSummary> search(
            String city,
            EventCategory category,
            LocalDate date,
            LocalDate dateFrom,
            LocalDate dateTo,
            BigDecimal maxPrice,
            String language,
            String q,
            Pageable pageable) {
        return search(new EventSearch(city, category, date, dateFrom, dateTo, maxPrice, language, q, java.util.List.of()), pageable);
    }

    @Cacheable(cacheNames = "event", key = "#id")
    @Transactional(readOnly = true)
    public EventDetails get(java.util.UUID id) {
        return eventRepository.findById(id).map(EventDetails::from).orElseThrow(() -> new NotFoundException("Event not found"));
    }
}

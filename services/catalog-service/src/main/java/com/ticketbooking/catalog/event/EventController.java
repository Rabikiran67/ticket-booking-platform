package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.common.PageResponse;
import com.ticketbooking.catalog.event.EventResponses.EventDetails;
import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import com.ticketbooking.catalog.show.ShowQueryService;
import com.ticketbooking.catalog.show.ShowResponses.EventShowsResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventQueryService eventQueryService;
    private final ShowQueryService showQueryService;

    public EventController(EventQueryService eventQueryService, ShowQueryService showQueryService) {
        this.eventQueryService = eventQueryService;
        this.showQueryService = showQueryService;
    }

    @GetMapping
    public PageResponse<EventSummary> search(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable) {
        return eventQueryService.search(city, category, date, dateFrom, dateTo, maxPrice, language, q, pageable);
    }

    @GetMapping("/{id}")
    public EventDetails get(@PathVariable UUID id) {
        return eventQueryService.get(id);
    }

    @GetMapping("/{id}/shows")
    public EventShowsResponse shows(
            @PathVariable UUID id,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        eventQueryService.get(id);
        return showQueryService.listForEvent(id, city, date);
    }
}

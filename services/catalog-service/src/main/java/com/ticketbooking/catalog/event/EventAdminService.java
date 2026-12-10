package com.ticketbooking.catalog.event;

import com.ticketbooking.catalog.common.ConflictException;
import com.ticketbooking.catalog.common.NotFoundException;
import com.ticketbooking.catalog.config.CatalogCache;
import com.ticketbooking.catalog.event.EventResponses.EventDetails;
import com.ticketbooking.catalog.show.ShowRepository;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventAdminService {

    private final EventRepository eventRepository;
    private final ShowRepository showRepository;
    private final CatalogCache catalogCache;

    public EventAdminService(EventRepository eventRepository, ShowRepository showRepository, CatalogCache catalogCache) {
        this.eventRepository = eventRepository;
        this.showRepository = showRepository;
        this.catalogCache = catalogCache;
    }

    @Transactional
    public EventDetails create(EventWriteRequest request) {
        Event event = eventRepository.save(toEvent(request));
        return EventDetails.from(event);
    }

    @CacheEvict(cacheNames = "event", key = "#id")
    @Transactional
    public EventDetails update(UUID id, EventWriteRequest request) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new NotFoundException("Event not found"));
        event.update(
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.language().trim(),
                request.durationMinutes(),
                request.ageRating().trim(),
                request.releaseDate(),
                request.posterUrl());
        catalogCache.evictShows(showRepository.findIdsByEventId(id));
        return EventDetails.from(event);
    }

    @CacheEvict(cacheNames = "event", key = "#id")
    @Transactional
    public void delete(UUID id) {
        Event event = eventRepository.findById(id).orElseThrow(() -> new NotFoundException("Event not found"));
        if (showRepository.existsByEventId(id)) {
            throw new ConflictException("Event has shows and cannot be deleted");
        }
        eventRepository.delete(event);
    }

    private static Event toEvent(EventWriteRequest request) {
        return new Event(
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.language().trim(),
                request.durationMinutes(),
                request.ageRating().trim(),
                request.releaseDate(),
                request.posterUrl());
    }
}

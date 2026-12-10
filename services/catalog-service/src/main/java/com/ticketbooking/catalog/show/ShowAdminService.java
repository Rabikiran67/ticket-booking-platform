package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.common.BadRequestException;
import com.ticketbooking.catalog.common.ConflictException;
import com.ticketbooking.catalog.common.NotFoundException;
import com.ticketbooking.catalog.event.Event;
import com.ticketbooking.catalog.event.EventRepository;
import com.ticketbooking.catalog.show.ShowResponses.ShowDetails;
import com.ticketbooking.catalog.show.ShowWriteRequest.PriceRequest;
import com.ticketbooking.catalog.venue.Screen;
import com.ticketbooking.catalog.venue.ScreenRepository;
import com.ticketbooking.catalog.venue.SeatRepository;
import com.ticketbooking.catalog.venue.SeatType;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShowAdminService {

    private final ShowRepository showRepository;
    private final ShowPriceRepository showPriceRepository;
    private final EventRepository eventRepository;
    private final ScreenRepository screenRepository;
    private final SeatRepository seatRepository;
    private final ShowQueryService showQueryService;

    public ShowAdminService(
            ShowRepository showRepository,
            ShowPriceRepository showPriceRepository,
            EventRepository eventRepository,
            ScreenRepository screenRepository,
            SeatRepository seatRepository,
            ShowQueryService showQueryService) {
        this.showRepository = showRepository;
        this.showPriceRepository = showPriceRepository;
        this.eventRepository = eventRepository;
        this.screenRepository = screenRepository;
        this.seatRepository = seatRepository;
        this.showQueryService = showQueryService;
    }

    @Transactional
    public ShowDetails create(ShowWriteRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BadRequestException("End time must be after the start time");
        }
        if (!request.startTime().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new BadRequestException("Start time must be in the future");
        }
        Event event = eventRepository.findById(request.eventId()).orElseThrow(() -> new NotFoundException("Event not found"));
        Screen screen = screenRepository.findById(request.screenId()).orElseThrow(() -> new NotFoundException("Screen not found"));
        if (showRepository.countOverlapping(screen.getId(), request.startTime(), request.endTime()) > 0) {
            throw new ConflictException("A scheduled show already uses this screen during that time");
        }
        Set<SeatType> onScreen = new HashSet<>();
        seatRepository.findByScreenIdOrderByRowLabelAscSeatNumberAsc(screen.getId())
                .forEach(seat -> onScreen.add(seat.getSeatType()));
        Set<SeatType> priced = new HashSet<>();
        for (PriceRequest price : request.prices()) {
            if (!priced.add(price.seatType())) {
                throw new BadRequestException("Each seat type can have only one price");
            }
        }
        if (!priced.containsAll(onScreen)) {
            throw new BadRequestException("A price is required for every seat type on the screen");
        }
        Show show = saveOrConflict(new Show(event, screen, request.startTime(), request.endTime()));
        List<ShowPrice> prices = new ArrayList<>();
        for (PriceRequest price : request.prices()) {
            if (onScreen.contains(price.seatType())) {
                ShowPrice row = new ShowPrice(show, price.seatType(), price.price());
                show.addPrice(row);
                prices.add(row);
            }
        }
        showPriceRepository.saveAllAndFlush(prices);
        return showQueryService.loadDetails(show.getId());
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "show", key = "#id"),
            @CacheEvict(cacheNames = "showSeats", key = "#id")
    })
    @Transactional
    public ShowDetails cancel(UUID id) {
        Show show = showRepository.findById(id).orElseThrow(() -> new NotFoundException("Show not found"));
        show.cancel();
        showRepository.saveAndFlush(show);
        return showQueryService.loadDetails(id);
    }

    private Show saveOrConflict(Show show) {
        try {
            return showRepository.saveAndFlush(show);
        } catch (DataIntegrityViolationException exception) {
            if (isOverlap(exception)) {
                throw new ConflictException("A scheduled show already uses this screen during that time");
            }
            throw exception;
        }
    }

    private static boolean isOverlap(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && (message.contains("shows_no_scheduled_overlap") || message.contains("23P01"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}

package com.ticketbooking.catalog.show;

import com.ticketbooking.catalog.common.NotFoundException;
import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import com.ticketbooking.catalog.show.ShowResponses.EventShowsResponse;
import com.ticketbooking.catalog.show.ShowResponses.PriceLine;
import com.ticketbooking.catalog.show.ShowResponses.SeatLayout;
import com.ticketbooking.catalog.show.ShowResponses.SeatRow;
import com.ticketbooking.catalog.show.ShowResponses.SeatView;
import com.ticketbooking.catalog.show.ShowResponses.ShowDetails;
import com.ticketbooking.catalog.show.ShowResponses.ShowSummary;
import com.ticketbooking.catalog.show.ShowResponses.VenueShows;
import com.ticketbooking.catalog.venue.Seat;
import com.ticketbooking.catalog.venue.SeatRepository;
import com.ticketbooking.catalog.venue.SeatType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShowQueryService {

    private final ShowRepository showRepository;
    private final SeatRepository seatRepository;

    public ShowQueryService(ShowRepository showRepository, SeatRepository seatRepository) {
        this.showRepository = showRepository;
        this.seatRepository = seatRepository;
    }

    @Transactional(readOnly = true)
    public EventShowsResponse listForEvent(UUID eventId, String city, LocalDate date) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime from = now;
        OffsetDateTime to = now.plusYears(2);
        if (date != null) {
            OffsetDateTime dayStart = date.atStartOfDay().atOffset(ZoneOffset.UTC);
            from = dayStart.isAfter(now) ? dayStart : now;
            to = dayStart.plusDays(1);
            if (!from.isBefore(to)) {
                return new EventShowsResponse(eventId, List.of());
            }
        }
        String cityFilter = city == null ? "" : city.trim();
        List<Show> shows = showRepository.findUpcoming(eventId, from, to, cityFilter);
        Map<UUID, VenueShows> grouped = new LinkedHashMap<>();
        for (Show show : shows) {
            var venue = show.getScreen().getVenue();
            VenueShows bucket = grouped.computeIfAbsent(
                    venue.getId(),
                    id -> new VenueShows(venue.getId(), venue.getName(), venue.getCity(), new ArrayList<>()));
            bucket.shows().add(new ShowSummary(
                    show.getId(),
                    show.getStartTime(),
                    show.getEndTime(),
                    show.getScreen().getName(),
                    show.getStatus().name()));
        }
        return new EventShowsResponse(eventId, List.copyOf(grouped.values()));
    }

    @Cacheable(cacheNames = "show", key = "#id")
    @Transactional(readOnly = true)
    public ShowDetails get(UUID id) {
        return loadDetails(id);
    }

    @Transactional(readOnly = true)
    public ShowDetails loadDetails(UUID id) {
        Show show = load(id);
        List<PriceLine> prices = show.getPrices().stream()
                .map(price -> new PriceLine(price.getSeatType().name(), price.getPrice()))
                .toList();
        var venue = show.getScreen().getVenue();
        return new ShowDetails(
                show.getId(),
                show.getStartTime(),
                show.getEndTime(),
                show.getStatus().name(),
                EventSummary.from(show.getEvent()),
                venue.getId(),
                venue.getName(),
                venue.getCity(),
                show.getScreen().getName(),
                prices);
    }

    @Cacheable(cacheNames = "showSeats", key = "#id")
    @Transactional(readOnly = true)
    public SeatLayout seats(UUID id) {
        Show show = load(id);
        Map<SeatType, BigDecimal> prices = new LinkedHashMap<>();
        for (ShowPrice price : show.getPrices()) {
            prices.put(price.getSeatType(), price.getPrice());
        }
        List<Seat> seats = seatRepository.findByScreenIdOrderByRowLabelAscSeatNumberAsc(show.getScreen().getId());
        Map<String, List<SeatView>> rows = new LinkedHashMap<>();
        for (Seat seat : seats) {
            BigDecimal price = prices.get(seat.getSeatType());
            if (price == null) {
                throw new NotFoundException("No price for seat type " + seat.getSeatType());
            }
            rows.computeIfAbsent(seat.getRowLabel(), label -> new ArrayList<>())
                    .add(new SeatView(seat.getId(), seat.getSeatNumber(), seat.getSeatType().name(), price));
        }
        List<SeatRow> rowViews = rows.entrySet().stream().map(entry -> new SeatRow(entry.getKey(), entry.getValue())).toList();
        return new SeatLayout(show.getId(), show.getScreen().getName(), rowViews);
    }

    private Show load(UUID id) {
        return showRepository.findDetailedById(id).orElseThrow(() -> new NotFoundException("Show not found"));
    }
}

package com.ticketbooking.catalog.venue;

import com.ticketbooking.catalog.common.BadRequestException;
import com.ticketbooking.catalog.venue.VenueResponse.ScreenResponse;
import com.ticketbooking.catalog.venue.VenueWriteRequest.ScreenPlan;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VenueAdminService {

    private final VenueRepository venueRepository;
    private final ScreenRepository screenRepository;
    private final SeatRepository seatRepository;

    public VenueAdminService(
            VenueRepository venueRepository, ScreenRepository screenRepository, SeatRepository seatRepository) {
        this.venueRepository = venueRepository;
        this.screenRepository = screenRepository;
        this.seatRepository = seatRepository;
    }

    @CacheEvict(cacheNames = "cities", allEntries = true)
    @Transactional
    public VenueResponse create(VenueWriteRequest request) {
        Venue venue = venueRepository.save(new Venue(request.name().trim(), request.city().trim(), request.address().trim()));
        List<ScreenResponse> screens = new ArrayList<>();
        Set<String> screenNames = new HashSet<>();
        for (ScreenPlan plan : request.screens()) {
            String screenName = plan.name().trim();
            if (!screenNames.add(screenName.toLowerCase(Locale.ROOT))) {
                throw new BadRequestException("Screen names must be unique inside a venue");
            }
            Screen screen = screenRepository.save(new Screen(venue, screenName));
            List<Seat> seats = seatsFor(screen, plan);
            seatRepository.saveAll(seats);
            screens.add(new ScreenResponse(screen.getId(), screen.getName(), seats.size()));
        }
        return new VenueResponse(venue.getId(), venue.getName(), venue.getCity(), venue.getAddress(), screens);
    }

    private static List<Seat> seatsFor(Screen screen, ScreenPlan plan) {
        Set<String> premium = labels(plan.premiumRows());
        Set<String> recliner = labels(plan.reclinerRows());
        List<Seat> seats = new ArrayList<>();
        for (int row = 1; row <= plan.rows(); row++) {
            String label = String.valueOf((char) ('A' + row - 1));
            if (premium.contains(label) && recliner.contains(label)) {
                throw new BadRequestException("Row " + label + " cannot be both PREMIUM and RECLINER");
            }
            SeatType type = SeatType.REGULAR;
            if (recliner.contains(label)) {
                type = SeatType.RECLINER;
            } else if (premium.contains(label)) {
                type = SeatType.PREMIUM;
            }
            for (int number = 1; number <= plan.seatsPerRow(); number++) {
                seats.add(new Seat(screen, label, number, type));
            }
        }
        for (String label : premium) {
            if (label.charAt(0) - 'A' + 1 > plan.rows()) {
                throw new BadRequestException("Premium row " + label + " is outside the seat plan");
            }
        }
        for (String label : recliner) {
            if (label.charAt(0) - 'A' + 1 > plan.rows()) {
                throw new BadRequestException("Recliner row " + label + " is outside the seat plan");
            }
        }
        return seats;
    }

    private static Set<String> labels(List<String> rows) {
        Set<String> labels = new HashSet<>();
        if (rows == null) {
            return labels;
        }
        for (String row : rows) {
            String label = row.trim().toUpperCase(Locale.ROOT);
            if (label.length() != 1 || label.charAt(0) < 'A' || label.charAt(0) > 'Z') {
                throw new BadRequestException("Row labels must be a single letter from A to Z");
            }
            labels.add(label);
        }
        return labels;
    }
}

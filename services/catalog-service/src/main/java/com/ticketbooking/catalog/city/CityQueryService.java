package com.ticketbooking.catalog.city;

import com.ticketbooking.catalog.venue.VenueRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CityQueryService {

    private final VenueRepository venueRepository;

    public CityQueryService(VenueRepository venueRepository) {
        this.venueRepository = venueRepository;
    }

    @Cacheable(cacheNames = "cities")
    @Transactional(readOnly = true)
    public CitiesResponse list() {
        return new CitiesResponse(venueRepository.findDistinctCities());
    }
}

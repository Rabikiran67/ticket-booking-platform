package com.ticketbooking.catalog.venue;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VenueRepository extends JpaRepository<Venue, UUID> {

    @Query("select distinct v.city from Venue v order by v.city")
    List<String> findDistinctCities();
}

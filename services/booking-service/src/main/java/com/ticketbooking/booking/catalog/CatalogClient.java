package com.ticketbooking.booking.catalog;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange("/api/v1/shows")
public interface CatalogClient {

    @GetExchange("/{showId}")
    CatalogShow getShow(@PathVariable("showId") UUID showId);

    @GetExchange("/{showId}/seats")
    CatalogSeatLayout getSeats(@PathVariable("showId") UUID showId);
}

package com.ticketbooking.booking.catalog;

import com.ticketbooking.booking.common.BadRequestException;
import com.ticketbooking.booking.common.ConflictException;
import com.ticketbooking.booking.common.NotFoundException;
import com.ticketbooking.booking.common.ServiceUnavailableException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class CatalogGateway {

    private static final Logger log = LoggerFactory.getLogger(CatalogGateway.class);

    private final CatalogClient catalogClient;

    public CatalogGateway(CatalogClient catalogClient) {
        this.catalogClient = catalogClient;
    }

    public CatalogShow getShow(UUID showId) {
        return call(() -> catalogClient.getShow(showId));
    }

    public CatalogSeatLayout getSeats(UUID showId) {
        return call(() -> catalogClient.getSeats(showId));
    }

    public CatalogShow requireBookable(UUID showId) {
        CatalogShow show = getShow(showId);
        if (!"SCHEDULED".equals(show.status())) {
            throw new ConflictException("Show is not scheduled");
        }
        if (show.startTime() == null || !show.startTime().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new BadRequestException("Show has already started");
        }
        if (show.event() == null || show.event().title() == null || show.event().title().isBlank()
                || show.venueName() == null || show.venueName().isBlank()
                || show.screenName() == null || show.screenName().isBlank()) {
            throw new BadRequestException("Show is missing its event");
        }
        return show;
    }

    private <T> T call(CatalogCall<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new NotFoundException("Show not found");
            }
            log.warn("Catalog responded with {}", exception.getStatusCode().value());
            throw new ServiceUnavailableException("Catalog is unavailable");
        } catch (RestClientException exception) {
            log.warn("Catalog call failed: {}", exception.getMessage());
            throw new ServiceUnavailableException("Catalog is unavailable");
        }
    }

    @FunctionalInterface
    private interface CatalogCall<T> {
        T get();
    }
}

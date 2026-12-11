package com.ticketbooking.booking.ticket;

import com.ticketbooking.booking.booking.BookingService;
import com.ticketbooking.booking.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketController {

    private final BookingService bookingService;

    public TicketController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping(value = "/api/v1/bookings/{id}/ticket.png", produces = MediaType.IMAGE_PNG_VALUE)
    public byte[] png(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return bookingService.ticketPng(CurrentUser.id(jwt), id);
    }

    @PostMapping("/api/v1/tickets/check-in")
    @PreAuthorize("hasRole('ADMIN')")
    public CheckInResponse checkIn(@Valid @RequestBody CheckInRequest request) {
        return bookingService.checkIn(request.ticketToken());
    }

    public record CheckInRequest(@NotBlank String ticketToken) {
    }

    public record CheckInResponse(UUID bookingId, OffsetDateTime checkedInAt) {
    }
}

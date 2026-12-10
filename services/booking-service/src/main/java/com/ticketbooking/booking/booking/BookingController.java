package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.booking.BookingResponses.BookingCheckout;
import com.ticketbooking.booking.booking.BookingResponses.BookingResponse;
import com.ticketbooking.booking.booking.BookingService.StartedBooking;
import com.ticketbooking.booking.common.PageResponse;
import com.ticketbooking.booking.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<BookingCheckout> confirm(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody ConfirmRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        StartedBooking result = bookingService.createFromHold(
                CurrentUser.id(jwt), jwt.getClaimAsString("email"), request.holdId(), idempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.booking());
    }

    @GetMapping("/me")
    public PageResponse<BookingResponse> mine(@AuthenticationPrincipal Jwt jwt, Pageable pageable) {
        return bookingService.mine(CurrentUser.id(jwt), pageable);
    }

    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return bookingService.get(CurrentUser.id(jwt), CurrentUser.isAdmin(jwt), id);
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return bookingService.cancel(CurrentUser.id(jwt), id);
    }
}

package com.ticketbooking.booking.booking;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/bookings")
public class PaymentResultController {

    private final BookingService bookingService;

    public PaymentResultController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/{bookingId}/payment-result")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void result(@PathVariable UUID bookingId, @Valid @RequestBody PaymentResultRequest request) {
        bookingService.applyPaymentResult(bookingId, request.paymentId(), request.status());
    }
}

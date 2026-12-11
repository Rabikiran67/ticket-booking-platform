package com.ticketbooking.payment.internal;

import com.ticketbooking.payment.payment.Payment;
import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.payment.PaymentStatus;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class BookingNotifier {

    private static final Logger log = LoggerFactory.getLogger(BookingNotifier.class);

    private final PaymentRepository paymentRepository;
    private final BookingCall bookingCall;

    public BookingNotifier(PaymentRepository paymentRepository, BookingCall bookingCall) {
        this.paymentRepository = paymentRepository;
        this.bookingCall = bookingCall;
    }

    public void dispatch(Payment payment) {
        if (payment.isBookingNotified()) {
            return;
        }
        if (payment.getStatus() != PaymentStatus.SUCCEEDED && payment.getStatus() != PaymentStatus.FAILED) {
            return;
        }
        try {
            bookingCall.send(payment.getBookingId(), payment.getId(), payment.getStatus().name());
            markNotified(payment.getId());
        } catch (RuntimeException exception) {
            log.warn("booking-service was not updated for payment {}", payment.getId(), exception);
        }
    }

    @Transactional
    void markNotified(UUID paymentId) {
        paymentRepository.findById(paymentId).ifPresent(payment -> {
            payment.markBookingNotified();
            paymentRepository.save(payment);
        });
    }

    @Service
    static class BookingCall {

        private final RestClient bookingRestClient;

        BookingCall(RestClient bookingRestClient) {
            this.bookingRestClient = bookingRestClient;
        }

        @Retryable(
                includes = RestClientException.class,
                maxRetriesString = "${app.booking.retry.max-retries:3}",
                delayString = "${app.booking.retry.delay-ms:200}",
                multiplierString = "${app.booking.retry.multiplier:2}",
                maxDelayString = "${app.booking.retry.max-delay-ms:2000}",
                timeUnit = TimeUnit.MILLISECONDS)
        public void send(UUID bookingId, UUID paymentId, String status) {
            bookingRestClient.post()
                    .uri("/internal/bookings/{bookingId}/payment-result", bookingId)
                    .body(new BookingResult(paymentId, status))
                    .retrieve()
                    .toBodilessEntity();
        }
    }
}

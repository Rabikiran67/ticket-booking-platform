package com.ticketbooking.payment.internal;

import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.payment.PaymentStatus;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationRetryJob {

    private final PaymentRepository paymentRepository;
    private final BookingNotifier bookingNotifier;

    public NotificationRetryJob(PaymentRepository paymentRepository, BookingNotifier bookingNotifier) {
        this.paymentRepository = paymentRepository;
        this.bookingNotifier = bookingNotifier;
    }

    @Scheduled(fixedDelayString = "${app.booking.retry.scan-delay-ms:30000}")
    public void retryUnsent() {
        paymentRepository.findByBookingNotifiedFalseAndStatusIn(List.of(PaymentStatus.SUCCEEDED, PaymentStatus.FAILED))
                .forEach(bookingNotifier::dispatch);
    }
}

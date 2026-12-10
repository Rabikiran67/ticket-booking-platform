package com.ticketbooking.booking.booking;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BookingExpiryScheduler {

    private final BookingExpiryJob bookingExpiryJob;

    public BookingExpiryScheduler(BookingExpiryJob bookingExpiryJob) {
        this.bookingExpiryJob = bookingExpiryJob;
    }

    @Scheduled(fixedDelay = 30_000)
    public void expireDueBookings() {
        bookingExpiryJob.expireBatch();
    }
}

package com.ticketbooking.booking.kafka;

import com.ticketbooking.booking.booking.BookingService;
import com.ticketbooking.booking.booking.DuplicateEventException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventsListener {

    private final PaymentEventParser parser;
    private final BookingService bookingService;

    public PaymentEventsListener(PaymentEventParser parser, BookingService bookingService) {
        this.parser = parser;
        this.bookingService = bookingService;
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_EVENTS, groupId = "booking-service")
    public void onPayment(String payload) {
        Object event = parser.parse(payload);
        try {
            bookingService.applyIncomingPayment(event);
        } catch (DuplicateEventException exception) {
            // Another delivery of this eventId already committed.
        }
    }
}

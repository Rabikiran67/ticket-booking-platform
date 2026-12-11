package com.ticketbooking.notification.kafka;

import com.ticketbooking.notification.mail.TicketMailer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class BookingEventsListener {

    private final BookingEventParser parser;
    private final TicketMailer ticketMailer;

    public BookingEventsListener(BookingEventParser parser, TicketMailer ticketMailer) {
        this.parser = parser;
        this.ticketMailer = ticketMailer;
    }

    @KafkaListener(topics = KafkaTopics.BOOKING_EVENTS, groupId = "notification-service")
    public void onBooking(String payload) {
        ticketMailer.deliver(parser.parse(payload));
    }
}

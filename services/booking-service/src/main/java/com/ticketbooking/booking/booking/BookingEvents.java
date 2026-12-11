package com.ticketbooking.booking.booking;

import com.ticketbooking.events.BookingCancelled;
import com.ticketbooking.events.BookingConfirmed;
import com.ticketbooking.events.BookingExpired;
import com.ticketbooking.events.SeatLine;
import com.ticketbooking.booking.kafka.KafkaTopics;
import com.ticketbooking.booking.outbox.OutboxAppender;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class BookingEvents {

    private final OutboxAppender outboxAppender;

    public BookingEvents(OutboxAppender outboxAppender) {
        this.outboxAppender = outboxAppender;
    }

    public void confirmed(Booking booking) {
        List<SeatLine> seats = booking.getSeats().stream()
                .filter(seat -> seat.getReleasedAt() == null)
                .map(seat -> new SeatLine(seat.getSeatLabel(), seat.getSeatType(), seat.getPrice()))
                .toList();
        BookingConfirmed event = BookingConfirmed.of(
                booking.getId(),
                booking.getUserId(),
                booking.getUserEmail(),
                booking.getShowId(),
                booking.getEventTitle(),
                booking.getVenueName(),
                booking.getScreenName(),
                booking.getShowStartTime(),
                seats,
                booking.getTotalAmount(),
                booking.getTicketToken());
        outboxAppender.append(event.eventId(), "Booking", booking.getId(), event.eventType(),
                KafkaTopics.BOOKING_EVENTS, booking.getId(), event);
    }

    public void cancelled(Booking booking, String reason, boolean refundExpected) {
        BookingCancelled event = BookingCancelled.of(
                booking.getId(),
                booking.getUserId(),
                booking.getUserEmail(),
                booking.getEventTitle(),
                booking.getShowStartTime(),
                reason,
                refundExpected);
        outboxAppender.append(event.eventId(), "Booking", booking.getId(), event.eventType(),
                KafkaTopics.BOOKING_EVENTS, booking.getId(), event);
    }

    public void expired(Booking booking) {
        BookingExpired event = BookingExpired.of(
                booking.getId(),
                booking.getUserId(),
                booking.getUserEmail(),
                booking.getEventTitle(),
                booking.getShowStartTime(),
                "Payment window ended",
                false);
        outboxAppender.append(event.eventId(), "Booking", booking.getId(), event.eventType(),
                KafkaTopics.BOOKING_EVENTS, booking.getId(), event);
    }
}

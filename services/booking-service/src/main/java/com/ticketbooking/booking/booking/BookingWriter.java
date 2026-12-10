package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.common.ConflictException;
import com.ticketbooking.booking.common.NotFoundException;
import com.ticketbooking.booking.hold.HoldInfo;
import com.ticketbooking.booking.hold.HoldSeat;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingWriter {

    private final BookingRepository bookingRepository;
    private final BookingEvents bookingEvents;

    public BookingWriter(BookingRepository bookingRepository, BookingEvents bookingEvents) {
        this.bookingRepository = bookingRepository;
        this.bookingEvents = bookingEvents;
    }

    @Transactional
    public Booking insert(
            UUID userId,
            String userEmail,
            HoldInfo hold,
            UUID idempotencyKey,
            OffsetDateTime expiresAt,
            ShowSnapshot show) {
        Booking booking = new Booking(userId, userEmail, hold.showId(), hold.totalAmount(), idempotencyKey, expiresAt, show);
        for (HoldSeat seat : hold.seats()) {
            booking.addSeat(new BookingSeat(
                    booking, hold.showId(), seat.seatId(), seat.label(), seat.seatType(), seat.price()));
        }
        try {
            return bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException exception) {
            if (mentions(exception, "uq_booking_seat_active")) {
                throw new ConflictException("Seat already booked");
            }
            if (mentions(exception, "user_id") || mentions(exception, "idempotency")) {
                throw new IdempotencyRaceException();
            }
            throw exception;
        }
    }

    @Transactional
    public Booking attachPayment(UUID bookingId, UUID paymentId) {
        Booking booking = bookingRepository.findWithSeatsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        booking.attachPayment(paymentId);
        return bookingRepository.saveAndFlush(booking);
    }

    @Transactional
    public void cancelAndRelease(UUID bookingId) {
        Booking booking = bookingRepository.findWithSeatsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        booking.cancel();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        booking.getSeats().forEach(seat -> seat.release(now));
        bookingRepository.saveAndFlush(booking);
        bookingEvents.cancelled(booking, "Payment service was unavailable", false);
    }

    private static boolean mentions(Throwable exception, String text) {
        Throwable current = exception;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains(text)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}

package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.common.ConflictException;
import com.ticketbooking.booking.hold.HoldInfo;
import com.ticketbooking.booking.hold.HoldSeat;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingWriter {

    private final BookingRepository bookingRepository;

    public BookingWriter(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public Booking insert(UUID userId, HoldInfo hold, UUID idempotencyKey) {
        Booking booking = new Booking(userId, hold.showId(), hold.totalAmount(), idempotencyKey);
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

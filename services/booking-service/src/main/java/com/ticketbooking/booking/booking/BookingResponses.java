package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.hold.HoldSeat;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class BookingResponses {

    private BookingResponses() {
    }

    public record BookingSeatView(UUID seatId, String label, String seatType, BigDecimal price) {
    }

    public record BookingResponse(
            UUID id,
            UUID showId,
            String status,
            BigDecimal totalAmount,
            List<BookingSeatView> seats,
            OffsetDateTime createdAt) {

        public static BookingResponse from(Booking booking) {
            return new BookingResponse(
                    booking.getId(),
                    booking.getShowId(),
                    booking.getStatus().name(),
                    booking.getTotalAmount(),
                    booking.getSeats().stream()
                            .map(seat -> new BookingSeatView(
                                    seat.getId().getSeatId(),
                                    seat.getSeatLabel(),
                                    seat.getSeatType(),
                                    seat.getPrice()))
                            .toList(),
                    booking.getCreatedAt());
        }

        public static List<BookingSeatView> fromHold(List<HoldSeat> seats) {
            return seats.stream()
                    .map(seat -> new BookingSeatView(seat.seatId(), seat.label(), seat.seatType(), seat.price()))
                    .toList();
        }
    }

    public record CreatedBooking(BookingResponse booking, boolean created) {
    }

    public record PaymentView(UUID paymentId, String checkoutUrl, BigDecimal amount) {
    }

    public record BookingCheckout(
            UUID bookingId,
            String status,
            OffsetDateTime expiresAt,
            PaymentView payment) {
    }
}

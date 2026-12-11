package com.ticketbooking.booking.availability;

import com.ticketbooking.booking.booking.ActiveSeat;
import com.ticketbooking.booking.booking.BookingSeatRepository;
import com.ticketbooking.booking.booking.BookingStatus;
import com.ticketbooking.booking.catalog.CatalogGateway;
import com.ticketbooking.booking.catalog.CatalogSeatLayout;
import com.ticketbooking.booking.hold.HoldService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class AvailabilityService {

    private final CatalogGateway catalogGateway;
    private final BookingSeatRepository bookingSeatRepository;
    private final StringRedisTemplate redis;

    public AvailabilityService(
            CatalogGateway catalogGateway,
            BookingSeatRepository bookingSeatRepository,
            StringRedisTemplate redis) {
        this.catalogGateway = catalogGateway;
        this.bookingSeatRepository = bookingSeatRepository;
        this.redis = redis;
    }

    public AvailabilityResponse forShow(UUID showId) {
        catalogGateway.getShow(showId);
        CatalogSeatLayout layout = catalogGateway.getSeats(showId);
        List<CatalogSeatLayout.Seat> seats = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        if (layout.rows() != null) {
            for (CatalogSeatLayout.Row row : layout.rows()) {
                if (row.seats() == null) {
                    continue;
                }
                for (CatalogSeatLayout.Seat seat : row.seats()) {
                    seats.add(seat);
                    labels.add(row.rowLabel() + "-" + seat.seatNumber());
                }
            }
        }
        List<String> keys = seats.stream().map(seat -> HoldService.seatKey(showId, seat.id())).toList();
        List<String> held = keys.isEmpty() ? List.of() : redis.opsForValue().multiGet(keys);
        Map<UUID, BookingStatus> active = new HashMap<>();
        for (ActiveSeat seat : bookingSeatRepository.findActiveSeats(showId)) {
            active.put(seat.seatId(), seat.status());
        }
        List<SeatAvailability> result = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            CatalogSeatLayout.Seat seat = seats.get(i);
            BookingStatus bookingStatus = active.get(seat.id());
            String status;
            if (bookingStatus == BookingStatus.CONFIRMED) {
                status = "BOOKED";
            } else if (bookingStatus == BookingStatus.PENDING_PAYMENT || (held != null && held.get(i) != null)) {
                status = "HELD";
            } else {
                status = "AVAILABLE";
            }
            result.add(new SeatAvailability(seat.id(), labels.get(i), seat.seatType(), seat.price(), status));
        }
        return new AvailabilityResponse(showId, result);
    }
}

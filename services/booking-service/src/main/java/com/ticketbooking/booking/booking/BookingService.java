package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.booking.BookingResponses.BookingResponse;
import com.ticketbooking.booking.booking.BookingResponses.CreatedBooking;
import com.ticketbooking.booking.catalog.CatalogGateway;
import com.ticketbooking.booking.common.BadRequestException;
import com.ticketbooking.booking.common.ConflictException;
import com.ticketbooking.booking.common.NotFoundException;
import com.ticketbooking.booking.common.PageResponse;
import com.ticketbooking.booking.hold.HoldInfo;
import com.ticketbooking.booking.hold.HoldService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingWriter bookingWriter;
    private final HoldService holdService;
    private final CatalogGateway catalogGateway;

    public BookingService(
            BookingRepository bookingRepository,
            BookingWriter bookingWriter,
            HoldService holdService,
            CatalogGateway catalogGateway) {
        this.bookingRepository = bookingRepository;
        this.bookingWriter = bookingWriter;
        this.holdService = holdService;
        this.catalogGateway = catalogGateway;
    }

    public CreatedBooking confirm(UUID userId, UUID holdId, UUID idempotencyKey) {
        return bookingRepository.findWithSeatsByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(booking -> new CreatedBooking(BookingResponse.from(booking), false))
                .orElseGet(() -> create(userId, holdId, idempotencyKey));
    }

    private CreatedBooking create(UUID userId, UUID holdId, UUID idempotencyKey) {
        HoldInfo hold = holdService.requireOwned(userId, holdId);
        catalogGateway.requireBookable(hold.showId());
        try {
            Booking booking = bookingWriter.insert(userId, hold, idempotencyKey);
            holdService.releaseStored(hold);
            return new CreatedBooking(BookingResponse.from(booking), true);
        } catch (IdempotencyRaceException exception) {
            Booking winner = bookingRepository.findWithSeatsByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException("Seat already booked"));
            return new CreatedBooking(BookingResponse.from(winner), false);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> mine(UUID userId, Pageable pageable) {
        Pageable newest = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(bookingRepository.findByUserId(userId, newest).map(BookingResponse::from));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID userId, boolean admin, UUID bookingId) {
        return BookingResponse.from(visible(userId, admin, bookingId));
    }

    @Transactional
    public BookingResponse cancel(UUID userId, UUID bookingId) {
        Booking booking = visible(userId, false, bookingId);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("Booking is already cancelled");
        }
        var show = catalogGateway.getShow(booking.getShowId());
        if (show.startTime() == null || !show.startTime().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new BadRequestException("The show has already started");
        }
        booking.cancel();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        booking.getSeats().forEach(seat -> seat.release(now));
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    private Booking visible(UUID userId, boolean admin, UUID bookingId) {
        Booking booking = bookingRepository.findWithSeatsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if (!admin && !booking.getUserId().equals(userId)) {
            throw new NotFoundException("Booking not found");
        }
        return booking;
    }
}

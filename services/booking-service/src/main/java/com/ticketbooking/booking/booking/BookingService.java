package com.ticketbooking.booking.booking;

import com.ticketbooking.booking.booking.BookingResponses.BookingCheckout;
import com.ticketbooking.booking.booking.BookingResponses.BookingResponse;
import com.ticketbooking.booking.booking.BookingResponses.PaymentView;
import com.ticketbooking.booking.catalog.CatalogGateway;
import com.ticketbooking.booking.common.BadRequestException;
import com.ticketbooking.booking.common.ConflictException;
import com.ticketbooking.booking.common.NotFoundException;
import com.ticketbooking.booking.common.PageResponse;
import com.ticketbooking.booking.common.ServiceUnavailableException;
import com.ticketbooking.booking.hold.HoldInfo;
import com.ticketbooking.booking.hold.HoldService;
import com.ticketbooking.booking.payment.PaymentClient;
import com.ticketbooking.booking.payment.PaymentOrder;
import com.ticketbooking.booking.payment.PaymentProperties;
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
    private final PaymentClient paymentClient;
    private final PaymentProperties paymentProperties;

    public BookingService(
            BookingRepository bookingRepository,
            BookingWriter bookingWriter,
            HoldService holdService,
            CatalogGateway catalogGateway,
            PaymentClient paymentClient,
            PaymentProperties paymentProperties) {
        this.bookingRepository = bookingRepository;
        this.bookingWriter = bookingWriter;
        this.holdService = holdService;
        this.catalogGateway = catalogGateway;
        this.paymentClient = paymentClient;
        this.paymentProperties = paymentProperties;
    }

    public StartedBooking createFromHold(UUID userId, UUID holdId, UUID idempotencyKey) {
        return bookingRepository.findWithSeatsByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(booking -> new StartedBooking(checkout(booking), false))
                .orElseGet(() -> create(userId, holdId, idempotencyKey));
    }

    private StartedBooking create(UUID userId, UUID holdId, UUID idempotencyKey) {
        HoldInfo hold = holdService.requireOwned(userId, holdId);
        catalogGateway.requireBookable(hold.showId());
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(paymentProperties.ttl());
        Booking booking;
        try {
            booking = bookingWriter.insert(userId, hold, idempotencyKey, expiresAt);
        } catch (IdempotencyRaceException exception) {
            Booking winner = bookingRepository.findWithSeatsByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .orElseThrow(() -> new ConflictException("Seat already booked"));
            return new StartedBooking(checkout(winner), false);
        }
        holdService.releaseStored(hold);
        try {
            PaymentOrder order = paymentClient.create(booking);
            booking = bookingWriter.attachPayment(booking.getId(), order.paymentId());
            return new StartedBooking(checkout(booking, order), true);
        } catch (ServiceUnavailableException exception) {
            bookingWriter.cancelAndRelease(booking.getId());
            throw exception;
        }
    }

    @Transactional
    public void applyPaymentResult(UUID bookingId, UUID paymentId, String status) {
        Booking booking = bookingRepository.findWithSeatsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if ("SUCCEEDED".equals(status)) {
            applySuccess(booking, paymentId);
            return;
        }
        if ("FAILED".equals(status)) {
            applyFailure(booking);
            return;
        }
        throw new BadRequestException("Payment status is not valid");
    }

    private void applySuccess(Booking booking, UUID paymentId) {
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return;
        }
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            booking.confirmPayment(paymentId);
            bookingRepository.saveAndFlush(booking);
            return;
        }
        if (booking.getStatus() == BookingStatus.EXPIRED || booking.getStatus() == BookingStatus.CANCELLED) {
            booking.attachPayment(paymentId);
            bookingRepository.saveAndFlush(booking);
            paymentClient.refund(paymentId);
            return;
        }
    }

    private void applyFailure(Booking booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED) {
            return;
        }
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            booking.cancel();
            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            booking.getSeats().forEach(seat -> seat.release(now));
            bookingRepository.saveAndFlush(booking);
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
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED) {
            throw new ConflictException("Booking is already cancelled");
        }
        var show = catalogGateway.getShow(booking.getShowId());
        if (show.startTime() == null || !show.startTime().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new BadRequestException("The show has already started");
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            if (booking.getPaymentId() == null) {
                throw new ConflictException("Payment cannot be refunded");
            }
            paymentClient.refund(booking.getPaymentId());
        }
        booking.cancel();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        booking.getSeats().forEach(seat -> seat.release(now));
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    private BookingCheckout checkout(Booking booking) {
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || booking.getPaymentId() == null) {
            return checkout(booking, null);
        }
        PaymentOrder order = paymentClient.create(booking);
        return checkout(booking, order);
    }

    private BookingCheckout checkout(Booking booking, PaymentOrder order) {
        PaymentView payment = order == null
                ? null
                : new PaymentView(order.paymentId(), order.checkoutUrl(), booking.getTotalAmount());
        return new BookingCheckout(booking.getId(), booking.getStatus().name(), booking.getExpiresAt(), payment);
    }

    private Booking visible(UUID userId, boolean admin, UUID bookingId) {
        Booking booking = bookingRepository.findWithSeatsById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if (!admin && !booking.getUserId().equals(userId)) {
            throw new NotFoundException("Booking not found");
        }
        return booking;
    }

    public record StartedBooking(BookingCheckout booking, boolean created) {
    }
}

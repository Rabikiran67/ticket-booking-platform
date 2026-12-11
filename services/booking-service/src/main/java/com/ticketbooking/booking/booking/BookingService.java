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
import com.ticketbooking.booking.realtime.SeatUpdatePublisher;
import com.ticketbooking.booking.ticket.QrCodes;
import com.ticketbooking.booking.ticket.TicketClaims;
import com.ticketbooking.booking.ticket.TicketController.CheckInResponse;
import com.ticketbooking.booking.ticket.TicketTokens;
import com.ticketbooking.events.PaymentFailed;
import com.ticketbooking.events.PaymentSucceeded;
import com.ticketbooking.events.RefundSucceeded;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingWriter bookingWriter;
    private final HoldService holdService;
    private final CatalogGateway catalogGateway;
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final PaymentClient paymentClient;
    private final PaymentProperties paymentProperties;
    private final BookingEvents bookingEvents;
    private final TicketTokens ticketTokens;
    private final QrCodes qrCodes;
    private final ProcessedEventRepository processedEvents;
    private final SeatUpdatePublisher seatUpdates;

    public BookingService(
            BookingRepository bookingRepository,
            BookingWriter bookingWriter,
            HoldService holdService,
            CatalogGateway catalogGateway,
            PaymentClient paymentClient,
            PaymentProperties paymentProperties,
            BookingEvents bookingEvents,
            TicketTokens ticketTokens,
            QrCodes qrCodes,
            ProcessedEventRepository processedEvents,
            SeatUpdatePublisher seatUpdates) {
        this.bookingRepository = bookingRepository;
        this.bookingWriter = bookingWriter;
        this.holdService = holdService;
        this.catalogGateway = catalogGateway;
        this.paymentClient = paymentClient;
        this.paymentProperties = paymentProperties;
        this.bookingEvents = bookingEvents;
        this.ticketTokens = ticketTokens;
        this.qrCodes = qrCodes;
        this.processedEvents = processedEvents;
        this.seatUpdates = seatUpdates;
    }

    public StartedBooking createFromHold(UUID userId, String email, UUID holdId, UUID idempotencyKey) {
        return bookingRepository.findWithSeatsByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(booking -> new StartedBooking(checkout(booking), false))
                .orElseGet(() -> create(userId, email, holdId, idempotencyKey));
    }

    private StartedBooking create(UUID userId, String email, UUID holdId, UUID idempotencyKey) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Token is missing an email");
        }
        HoldInfo hold = holdService.requireOwned(userId, holdId);
        var show = catalogGateway.requireBookable(hold.showId());
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(paymentProperties.ttl());
        ShowSnapshot snapshot = new ShowSnapshot(show.event().title(), show.venueName(), show.screenName(), show.startTime());
        Booking booking;
        try {
            booking = bookingWriter.insert(userId, email, hold, idempotencyKey, expiresAt, snapshot);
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
    public void applyIncomingPayment(Object event) {
        if (event instanceof PaymentSucceeded succeeded) {
            remember(succeeded.eventId(), succeeded.eventType());
            applyPaymentResult(succeeded.bookingId(), succeeded.paymentId(), "SUCCEEDED");
            return;
        }
        if (event instanceof PaymentFailed failed) {
            remember(failed.eventId(), failed.eventType());
            applyPaymentResult(failed.bookingId(), failed.paymentId(), "FAILED");
            return;
        }
        if (event instanceof RefundSucceeded refund) {
            remember(refund.eventId(), refund.eventType());
            return;
        }
        throw new BadRequestException("Payment event is not valid");
    }

    private void remember(UUID eventId, String eventType) {
        try {
            processedEvents.saveAndFlush(new ProcessedEvent(eventId, eventType));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateEventException();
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
            booking.issueTicket(ticketTokens.sign(booking));
            bookingRepository.saveAndFlush(booking);
            bookingEvents.confirmed(booking);
            seatUpdates.booked(booking.getShowId(), seatIds(booking));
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
            bookingEvents.cancelled(booking, "Payment failed", false);
            seatUpdates.available(booking.getShowId(), seatIds(booking));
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
        boolean refundExpected = booking.getStatus() == BookingStatus.CONFIRMED;
        if (refundExpected) {
            if (booking.getPaymentId() == null) {
                throw new ConflictException("Payment cannot be refunded");
            }
            paymentClient.refund(booking.getPaymentId());
        }
        booking.cancel();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        booking.getSeats().forEach(seat -> seat.release(now));
        Booking saved = bookingRepository.saveAndFlush(booking);
        bookingEvents.cancelled(saved, "Cancelled by the customer", refundExpected);
        seatUpdates.available(saved.getShowId(), seatIds(saved));
        return BookingResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public byte[] ticketPng(UUID userId, UUID bookingId) {
        Booking booking = visible(userId, false, bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED || booking.getTicketToken() == null) {
            throw new ConflictException("Ticket is not ready");
        }
        return qrCodes.png(booking.getTicketToken());
    }

    @Transactional
    public CheckInResponse checkIn(String ticketToken) {
        TicketClaims claims = ticketTokens.verify(ticketToken);
        Booking booking = bookingRepository.findWithSeatsById(claims.bookingId())
                .orElseThrow(() -> new BadRequestException("Ticket signature is not valid"));
        if (booking.getTicketToken() == null || !booking.getTicketToken().equals(ticketToken)) {
            throw new BadRequestException("Ticket signature is not valid");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("Ticket is not ready");
        }
        if (booking.getCheckedInAt() != null) {
            throw new ConflictException("already used");
        }
        LocalDate showDay = booking.getShowStartTime().atZoneSameInstant(INDIA).toLocalDate();
        if (!showDay.equals(LocalDate.now(INDIA))) {
            throw new BadRequestException("This ticket is not for today");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        booking.checkIn(now);
        bookingRepository.saveAndFlush(booking);
        return new CheckInResponse(booking.getId(), now);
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

    private static java.util.List<UUID> seatIds(Booking booking) {
        return booking.getSeats().stream().map(seat -> seat.getId().getSeatId()).toList();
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

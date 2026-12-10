package com.ticketbooking.payment.payment;

import com.ticketbooking.payment.common.BadRequestException;
import com.ticketbooking.payment.common.NotFoundException;
import com.ticketbooking.payment.gateway.GatewayOrder;
import com.ticketbooking.payment.gateway.PaymentGateway;
import com.ticketbooking.payment.payment.PaymentResponses.PaymentCreated;
import com.ticketbooking.payment.payment.PaymentResponses.PaymentDetails;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentGateway paymentGateway;

    public PaymentService(PaymentRepository paymentRepository, PaymentGateway paymentGateway) {
        this.paymentRepository = paymentRepository;
        this.paymentGateway = paymentGateway;
    }

    public PaymentCreated create(UUID idempotencyKey, CreatePaymentRequest request) {
        if (!request.bookingId().equals(idempotencyKey)) {
            throw new BadRequestException("Idempotency-Key must be the booking id");
        }
        return paymentRepository.findByBookingId(request.bookingId())
                .map(this::created)
                .orElseGet(() -> createNew(request));
    }

    public PaymentDetails get(UUID userId, UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new NotFoundException("Payment not found"));
        if (!payment.getUserId().equals(userId)) {
            throw new NotFoundException("Payment not found");
        }
        return PaymentDetails.from(payment);
    }

    private PaymentCreated createNew(CreatePaymentRequest request) {
        String currency = request.currency().toUpperCase(Locale.ROOT);
        Payment payment = new Payment(request.bookingId(), request.userId(), request.amountMinor(), currency);
        GatewayOrder order = paymentGateway.createOrder(payment.getId(), payment.getAmountMinor(), currency);
        payment.assignGatewayOrder(order.gatewayOrderId());
        try {
            paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException exception) {
            return paymentRepository.findByBookingId(request.bookingId())
                    .map(this::created)
                    .orElseThrow(() -> exception);
        }
        return created(payment);
    }

    private PaymentCreated created(Payment payment) {
        return new PaymentCreated(
                payment.getId(),
                payment.getGatewayOrderId(),
                paymentGateway.checkoutUrl(payment.getGatewayOrderId()),
                payment.getStatus().name());
    }
}

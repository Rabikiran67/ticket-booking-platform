package com.ticketbooking.payment.internal;

import com.ticketbooking.payment.payment.CreatePaymentRequest;
import com.ticketbooking.payment.payment.PaymentResponses.PaymentCreated;
import com.ticketbooking.payment.payment.PaymentResponses.RefundResult;
import com.ticketbooking.payment.payment.PaymentService;
import com.ticketbooking.payment.refund.RefundService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/payments")
public class InternalPaymentController {

    private final PaymentService paymentService;
    private final RefundService refundService;

    public InternalPaymentController(PaymentService paymentService, RefundService refundService) {
        this.paymentService = paymentService;
        this.refundService = refundService;
    }

    @PostMapping
    public PaymentCreated create(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.create(idempotencyKey, request);
    }

    @PostMapping("/{paymentId}/refund")
    public RefundResult refund(@PathVariable UUID paymentId) {
        return refundService.refund(paymentId);
    }
}

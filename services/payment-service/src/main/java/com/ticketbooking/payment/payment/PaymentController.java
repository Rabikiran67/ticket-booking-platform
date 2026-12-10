package com.ticketbooking.payment.payment;

import com.ticketbooking.payment.payment.PaymentResponses.PaymentDetails;
import com.ticketbooking.payment.security.CurrentUser;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/{id}")
    public PaymentDetails get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return paymentService.get(CurrentUser.id(jwt), id);
    }
}

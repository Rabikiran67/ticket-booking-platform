package com.ticketbooking.payment.gateway.mock;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MockCheckoutController {

    private final MockPaymentGateway mockPaymentGateway;

    public MockCheckoutController(MockPaymentGateway mockPaymentGateway) {
        this.mockPaymentGateway = mockPaymentGateway;
    }

    @PostMapping("/mock-gateway/orders/{gatewayOrderId}/pay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void pay(@PathVariable String gatewayOrderId, @Valid @RequestBody MockPayRequest request) {
        mockPaymentGateway.pay(gatewayOrderId, request.outcome(), request.duplicate());
    }
}

package com.ticketbooking.booking.payment;

import com.ticketbooking.booking.booking.Booking;
import com.ticketbooking.booking.common.Money;
import com.ticketbooking.booking.common.ServiceUnavailableException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PaymentClient {

    private static final Logger log = LoggerFactory.getLogger(PaymentClient.class);

    private final RestClient paymentRestClient;

    public PaymentClient(RestClient paymentRestClient) {
        this.paymentRestClient = paymentRestClient;
    }

    public PaymentOrder create(Booking booking) {
        try {
            return paymentRestClient.post()
                    .uri("/internal/payments")
                    .header("Idempotency-Key", booking.getId().toString())
                    .body(new CreatePaymentBody(
                            booking.getId(),
                            booking.getUserId(),
                            Money.toMinor(booking.getTotalAmount()),
                            "INR"))
                    .retrieve()
                    .body(PaymentOrder.class);
        } catch (RestClientException exception) {
            log.warn("payment-service rejected create for booking {}", booking.getId(), exception);
            throw new ServiceUnavailableException("Payment service is unavailable");
        }
    }

    public void refund(UUID paymentId) {
        try {
            paymentRestClient.post()
                    .uri("/internal/payments/{paymentId}/refund", paymentId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException exception) {
            log.warn("payment-service rejected refund {}", paymentId, exception);
            throw new ServiceUnavailableException("Payment service is unavailable");
        }
    }

    private record CreatePaymentBody(UUID bookingId, UUID userId, long amountMinor, String currency) {
    }
}

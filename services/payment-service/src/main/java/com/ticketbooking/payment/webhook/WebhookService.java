package com.ticketbooking.payment.webhook;

import com.ticketbooking.payment.common.BadRequestException;
import com.ticketbooking.payment.common.DuplicateWebhookException;
import com.ticketbooking.payment.common.Signatures;
import com.ticketbooking.payment.internal.BookingNotifier;
import com.ticketbooking.payment.payment.Payment;
import com.ticketbooking.payment.payment.PaymentRepository;
import com.ticketbooking.payment.security.WebhookProperties;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class WebhookService {

    private final WebhookProperties webhookProperties;
    private final WebhookWriter webhookWriter;
    private final PaymentRepository paymentRepository;
    private final BookingNotifier bookingNotifier;
    private final JsonMapper jsonMapper;

    public WebhookService(
            WebhookProperties webhookProperties,
            WebhookWriter webhookWriter,
            PaymentRepository paymentRepository,
            BookingNotifier bookingNotifier,
            JsonMapper jsonMapper) {
        this.webhookProperties = webhookProperties;
        this.webhookWriter = webhookWriter;
        this.paymentRepository = paymentRepository;
        this.bookingNotifier = bookingNotifier;
        this.jsonMapper = jsonMapper;
    }

    public void accept(String signature, byte[] body) {
        if (!Signatures.hmacMatches(webhookProperties.secret(), body, signature)) {
            throw new UnauthorizedWebhookException();
        }
        WebhookPayload payload = read(body);
        if (payload.eventId() == null || payload.eventId().isBlank() || payload.gatewayOrderId() == null) {
            throw new BadRequestException("Webhook body is not valid");
        }
        boolean notify;
        try {
            notify = webhookWriter.apply(payload);
        } catch (DuplicateWebhookException exception) {
            return;
        }
        if (notify) {
            paymentRepository.findByGatewayOrderId(payload.gatewayOrderId()).ifPresent(bookingNotifier::dispatch);
        }
    }

    private WebhookPayload read(byte[] body) {
        try {
            return jsonMapper.readValue(body, WebhookPayload.class);
        } catch (RuntimeException exception) {
            throw new BadRequestException("Webhook body is not valid");
        }
    }
}

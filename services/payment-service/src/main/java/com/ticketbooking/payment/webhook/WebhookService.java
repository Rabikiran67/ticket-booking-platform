package com.ticketbooking.payment.webhook;

import com.ticketbooking.payment.common.BadRequestException;
import com.ticketbooking.payment.common.DuplicateWebhookException;
import com.ticketbooking.payment.common.Signatures;
import com.ticketbooking.payment.security.WebhookProperties;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class WebhookService {

    private final WebhookProperties webhookProperties;
    private final WebhookWriter webhookWriter;
    private final JsonMapper jsonMapper;

    public WebhookService(WebhookProperties webhookProperties, WebhookWriter webhookWriter, JsonMapper jsonMapper) {
        this.webhookProperties = webhookProperties;
        this.webhookWriter = webhookWriter;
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
        try {
            webhookWriter.apply(payload);
        } catch (DuplicateWebhookException exception) {
            // The event id is already stored. A retried webhook changes nothing.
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

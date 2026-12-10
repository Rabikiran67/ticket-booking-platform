package com.ticketbooking.payment.webhook;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/api/v1/payments/webhooks/mock")
    @ResponseStatus(HttpStatus.OK)
    public void mock(
            @RequestHeader(value = "X-Signature", required = false) String signature,
            @RequestBody byte[] body) {
        webhookService.accept(signature, body);
    }
}

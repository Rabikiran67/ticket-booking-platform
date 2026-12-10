package com.ticketbooking.payment.gateway.mock;

import com.ticketbooking.payment.common.BadRequestException;
import com.ticketbooking.payment.common.NotFoundException;
import com.ticketbooking.payment.common.Signatures;
import com.ticketbooking.payment.config.MockGatewayProperties;
import com.ticketbooking.payment.gateway.GatewayOrder;
import com.ticketbooking.payment.gateway.PaymentGateway;
import com.ticketbooking.payment.security.WebhookProperties;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Service
@ConditionalOnProperty(name = "app.gateway.provider", havingValue = "mock", matchIfMissing = true)
public class MockPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(MockPaymentGateway.class);

    private final MockGatewayProperties delays;
    private final WebhookProperties webhookProperties;
    private final Environment environment;
    private final JsonMapper jsonMapper;
    private final RestClient restClient;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "mock-gateway");
        thread.setDaemon(true);
        return thread;
    });
    private final ConcurrentHashMap<String, StoredOrder> orders = new ConcurrentHashMap<>();

    public MockPaymentGateway(
            MockGatewayProperties delays,
            WebhookProperties webhookProperties,
            Environment environment,
            JsonMapper jsonMapper) {
        this.delays = delays;
        this.webhookProperties = webhookProperties;
        this.environment = environment;
        this.jsonMapper = jsonMapper;
        this.restClient = RestClient.builder().build();
    }

    @Override
    public GatewayOrder createOrder(UUID paymentId, long amountMinor, String currency) {
        String gatewayOrderId = "order_" + UUID.randomUUID().toString().replace("-", "");
        orders.put(gatewayOrderId, new StoredOrder(paymentId, amountMinor, currency, gatewayOrderId));
        return new GatewayOrder(gatewayOrderId, checkoutUrl(gatewayOrderId));
    }

    @Override
    public String checkoutUrl(String gatewayOrderId) {
        return selfBase() + "/mock-gateway/orders/" + gatewayOrderId + "/pay";
    }

    @Override
    public void requestRefund(String gatewayOrderId, String gatewayPaymentId, long amountMinor) {
        StoredOrder order = orders.get(gatewayOrderId);
        if (order == null) {
            throw new NotFoundException("Gateway order not found");
        }
        String eventId = UUID.randomUUID().toString();
        byte[] body = event(eventId, "refund.succeeded", order, gatewayPaymentId, amountMinor);
        schedule(body, delay());
    }

    public void pay(String gatewayOrderId, String outcome, boolean duplicate) {
        StoredOrder order = orders.get(gatewayOrderId);
        if (order == null) {
            throw new NotFoundException("Gateway order not found");
        }
        String type = switch (outcome) {
            case "SUCCESS" -> "payment.succeeded";
            case "FAILURE" -> "payment.failed";
            default -> throw new BadRequestException("outcome must be SUCCESS or FAILURE");
        };
        String gatewayPaymentId = "pay_" + UUID.randomUUID().toString().replace("-", "");
        order.gatewayPaymentId = gatewayPaymentId;
        String eventId = UUID.randomUUID().toString();
        byte[] body = event(eventId, type, order, gatewayPaymentId, order.amountMinor);
        Duration wait = delay();
        schedule(body, wait);
        if (duplicate) {
            schedule(body, wait.plusMillis(30));
        }
    }

    @PreDestroy
    void shutdown() {
        scheduler.shutdownNow();
    }

    private void schedule(byte[] body, Duration wait) {
        scheduler.schedule(() -> post(body), wait.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void post(byte[] body) {
        String signature = Signatures.hmacSha256Hex(webhookProperties.secret(), body);
        try {
            restClient.post()
                    .uri(selfBase() + "/api/v1/payments/webhooks/mock")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Signature", signature)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException exception) {
            log.warn("Mock gateway could not deliver the webhook", exception);
        }
    }

    private byte[] event(String eventId, String type, StoredOrder order, String gatewayPaymentId, long amountMinor) {
        return jsonMapper.writeValueAsBytes(new WebhookBody(
                eventId, type, order.gatewayOrderId, gatewayPaymentId, amountMinor));
    }

    private Duration delay() {
        long min = delays.minDelay().toMillis();
        long max = delays.maxDelay().toMillis();
        if (max <= min) {
            return Duration.ofMillis(min);
        }
        return Duration.ofMillis(ThreadLocalRandom.current().nextLong(min, max + 1));
    }

    private String selfBase() {
        String port = environment.getProperty("local.server.port");
        if (port == null || port.isBlank() || "0".equals(port)) {
            port = environment.getProperty("server.port", "8084");
        }
        return "http://127.0.0.1:" + port;
    }

    private static final class StoredOrder {
        private final UUID paymentId;
        private final long amountMinor;
        private final String currency;
        private final String gatewayOrderId;
        private volatile String gatewayPaymentId;

        private StoredOrder(UUID paymentId, long amountMinor, String currency, String gatewayOrderId) {
            this.paymentId = paymentId;
            this.amountMinor = amountMinor;
            this.currency = currency;
            this.gatewayOrderId = gatewayOrderId;
        }
    }

    private record WebhookBody(
            String eventId,
            String type,
            String gatewayOrderId,
            String gatewayPaymentId,
            long amountMinor) {
    }
}

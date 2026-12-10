package com.ticketbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.ticketbooking.payment.common.Signatures;
import com.ticketbooking.payment.internal.NotificationRetryJob;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class PaymentServiceIT {

    private static final String WEBHOOK_SECRET = "test-webhook-secret-at-least-32b";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    private static BookingStub bookings;

    @DynamicPropertySource
    static void booking(DynamicPropertyRegistry registry) throws Exception {
        if (bookings == null) {
            bookings = new BookingStub();
        }
        registry.add("app.booking.base-url", bookings::baseUrl);
    }

    @AfterAll
    static void stopStub() {
        if (bookings != null) {
            bookings.stop();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NotificationRetryJob notificationRetryJob;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM refunds");
        jdbc.update("DELETE FROM processed_webhook_events");
        jdbc.update("DELETE FROM payments");
        bookings.fail(false);
    }

    @Test
    void creatingTheSameBookingTwiceReturnsOnePayment() throws Exception {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        MvcResult first = create(bookingId, userId);
        MvcResult second = create(bookingId, userId);
        String paymentId = JsonPath.read(first.getResponse().getContentAsString(), "$.paymentId");
        assertThat(JsonPath.read(second.getResponse().getContentAsString(), "$.paymentId").toString()).isEqualTo(paymentId);
        assertThat(count("payments")).isEqualTo(1);
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).header("Authorization", "Bearer " + token(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CREATED"));
        mockMvc.perform(get("/api/v1/payments/{id}", paymentId).header("Authorization", "Bearer " + token(UUID.randomUUID())))
                .andExpect(status().isNotFound());
    }

    @Test
    void aSuccessfulCheckoutNotifiesBooking() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MvcResult created = create(bookingId, UUID.randomUUID());
        String body = created.getResponse().getContentAsString();
        String orderId = JsonPath.read(body, "$.gatewayOrderId");
        mockMvc.perform(post("/mock-gateway/orders/{id}/pay", orderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"SUCCESS\"}"))
                .andExpect(status().isAccepted());
        waitUntil(() -> "SUCCEEDED".equals(statusOf(bookingId)) && bookings.calls() >= 1);
        assertThat(notified(bookingId)).isTrue();
        assertThat(bookings.bodies().getFirst()).contains("SUCCEEDED");
    }

    @Test
    void aBadSignatureIsRejectedAndADuplicateEventIsIgnored() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MvcResult created = create(bookingId, UUID.randomUUID());
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.gatewayOrderId");
        String event = webhook("evt-1", "payment.succeeded", orderId, "pay_1");
        mockMvc.perform(post("/api/v1/payments/webhooks/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", "deadbeef")
                        .content(event))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid webhook signature"));
        assertThat(statusOf(bookingId)).isEqualTo("CREATED");
        assertThat(count("processed_webhook_events")).isZero();

        String signature = Signatures.hmacSha256Hex(WEBHOOK_SECRET, event.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/payments/webhooks/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature)
                        .content(event))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/payments/webhooks/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature)
                        .content(event))
                .andExpect(status().isOk());
        assertThat(statusOf(bookingId)).isEqualTo("SUCCEEDED");
        assertThat(count("processed_webhook_events")).isEqualTo(1);
        assertThat(bookings.calls()).isEqualTo(1);
    }

    @Test
    void bookingDowntimeIsRetriedLater() throws Exception {
        bookings.fail(true);
        UUID bookingId = UUID.randomUUID();
        MvcResult created = create(bookingId, UUID.randomUUID());
        String orderId = JsonPath.read(created.getResponse().getContentAsString(), "$.gatewayOrderId");
        String event = webhook("evt-down", "payment.succeeded", orderId, "pay_down");
        String signature = Signatures.hmacSha256Hex(WEBHOOK_SECRET, event.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/payments/webhooks/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", signature)
                        .content(event))
                .andExpect(status().isOk());
        assertThat(statusOf(bookingId)).isEqualTo("SUCCEEDED");
        assertThat(notified(bookingId)).isFalse();
        int attemptsWhileDown = bookings.calls();
        assertThat(attemptsWhileDown).isGreaterThan(1);

        bookings.fail(false);
        notificationRetryJob.retryUnsent();
        assertThat(notified(bookingId)).isTrue();
        assertThat(bookings.calls()).isGreaterThan(attemptsWhileDown);
    }

    @Test
    void aRefundMovesFromPendingToRefunded() throws Exception {
        UUID bookingId = UUID.randomUUID();
        MvcResult created = create(bookingId, UUID.randomUUID());
        String body = created.getResponse().getContentAsString();
        String paymentId = JsonPath.read(body, "$.paymentId");
        String orderId = JsonPath.read(body, "$.gatewayOrderId");
        String event = webhook("evt-pay", "payment.succeeded", orderId, "pay_refund");
        mockMvc.perform(post("/api/v1/payments/webhooks/mock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Signature", Signatures.hmacSha256Hex(WEBHOOK_SECRET, event.getBytes(StandardCharsets.UTF_8)))
                        .content(event))
                .andExpect(status().isOk());
        mockMvc.perform(post("/internal/payments/{id}/refund", paymentId)
                        .header("X-Internal-Api-Key", "test-internal-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUND_PENDING"));
        assertThat(statusOf(bookingId)).isEqualTo("REFUND_PENDING");
        waitUntil(() -> "REFUNDED".equals(statusOf(bookingId)));
        Integer refunds = jdbc.queryForObject(
                "SELECT count(*) FROM refunds WHERE status = 'SUCCEEDED'", Integer.class);
        assertThat(refunds).isEqualTo(1);
        mockMvc.perform(post("/internal/payments/{id}/refund", paymentId)
                        .header("X-Internal-Api-Key", "test-internal-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));
        assertThat(count("refunds")).isEqualTo(1);
    }

    private MvcResult create(UUID bookingId, UUID userId) throws Exception {
        String body = """
                {"bookingId":"%s","userId":"%s","amountMinor":20000,"currency":"INR"}
                """.formatted(bookingId, userId);
        return mockMvc.perform(post("/internal/payments")
                        .header("X-Internal-Api-Key", "test-internal-key")
                        .header("Idempotency-Key", bookingId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
    }

    private String statusOf(UUID bookingId) {
        return jdbc.queryForObject("SELECT status FROM payments WHERE booking_id = ?", String.class, bookingId);
    }

    private boolean notified(UUID bookingId) {
        Boolean value = jdbc.queryForObject(
                "SELECT booking_notified FROM payments WHERE booking_id = ?", Boolean.class, bookingId);
        return Boolean.TRUE.equals(value);
    }

    private int count(String table) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
        return rows == null ? 0 : rows;
    }

    private static String webhook(String eventId, String type, String orderId, String paymentId) {
        return """
                {"eventId":"%s","type":"%s","gatewayOrderId":"%s","gatewayPaymentId":"%s","amountMinor":20000}
                """.formatted(eventId, type, orderId, paymentId);
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(40);
        }
        throw new AssertionError("condition was not met in time");
    }

    private static String token(UUID userId) {
        SecretKey key = new SecretKeySpec(
                "test-only-secret-must-be-32-bytes-min".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ticket-booking/user-service")
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("email", "user@example.com")
                .claim("roles", List.of("USER"))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}

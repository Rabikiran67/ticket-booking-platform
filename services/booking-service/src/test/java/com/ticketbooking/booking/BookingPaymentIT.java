package com.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.redis.testcontainers.RedisContainer;
import com.ticketbooking.booking.booking.BookingExpiryJob;
import com.ticketbooking.booking.ticket.TicketClaims;
import com.ticketbooking.booking.ticket.TicketTokens;
import com.ticketbooking.events.PaymentFailed;
import com.ticketbooking.events.PaymentSucceeded;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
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
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class BookingPaymentIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    @ServiceConnection
    static final RedisContainer redis = new RedisContainer("redis:8.12.2");

    private static CatalogStub catalog;
    private static PaymentStub payments;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) throws Exception {
        if (catalog == null) {
            catalog = new CatalogStub();
        }
        if (payments == null) {
            payments = new PaymentStub();
        }
        registry.add("app.catalog.base-url", catalog::baseUrl);
        registry.add("app.payment.base-url", payments::baseUrl);
        SharedKafka.register(registry);
    }

    @AfterAll
    static void stopStubs() {
        if (catalog != null) {
            catalog.stop();
        }
        if (payments != null) {
            payments.stop();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private BookingExpiryJob bookingExpiryJob;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private TicketTokens ticketTokens;

    @BeforeEach
    void clean() {
        bookingExpiryJob.pauseAfterLockForTest(null);
        jdbc.update("DELETE FROM booking_seats");
        jdbc.update("DELETE FROM bookings");
        jdbc.update("DELETE FROM processed_events");
        jdbc.update("DELETE FROM outbox_events");
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
        catalog.down(false);
        catalog.startInFuture();
        payments.down(false);
    }

    @Test
    void paymentSuccessConfirmsTheBooking() throws Exception {
        String token = token(UUID.randomUUID());
        Created created = book(token, CatalogStub.SEAT_1);
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[0].status").value("HELD"));
        publish(created.bookingId(), created.paymentId(), "SUCCEEDED");
        awaitStatus(created.bookingId(), "CONFIRMED");
        publish(created.bookingId(), created.paymentId(), "SUCCEEDED");
        awaitStatus(created.bookingId(), "CONFIRMED");
        mockMvc.perform(get("/api/v1/bookings/{id}", created.bookingId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[0].status").value("BOOKED"));
        assertThat(payments.refunds()).isEmpty();
    }

    @Test
    void paymentFailureCancelsAndReleasesSeats() throws Exception {
        String token = token(UUID.randomUUID());
        Created created = book(token, CatalogStub.SEAT_2);
        publish(created.bookingId(), created.paymentId(), "FAILED");
        awaitStatus(created.bookingId(), "CANCELLED");
        publish(created.bookingId(), created.paymentId(), "FAILED");
        awaitStatus(created.bookingId(), "CANCELLED");
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[1].status").value("AVAILABLE"));
    }

    @Test
    void anExpiredBookingStaysExpiredAndRequestsARefund() throws Exception {
        String token = token(UUID.randomUUID());
        Created created = book(token, CatalogStub.SEAT_3);
        jdbc.update("UPDATE bookings SET expires_at = now() - interval '1 minute' WHERE id = ?", created.bookingId());
        List<UUID> expired = bookingExpiryJob.expireBatch();
        assertThat(expired).containsExactly(created.bookingId());
        assertThat(statusOf(created.bookingId())).isEqualTo("EXPIRED");
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[2].status").value("AVAILABLE"));
        publish(created.bookingId(), created.paymentId(), "SUCCEEDED");
        await().atMost(Duration.ofSeconds(15)).until(() -> payments.refunds().contains(created.paymentId().toString()));
        assertThat(statusOf(created.bookingId())).isEqualTo("EXPIRED");
        assertThat(payments.refunds()).containsExactly(created.paymentId().toString());
    }

    @Test
    void twoExpiryJobsDoNotExpireTheSameBookingTwice() throws Exception {
        String token = token(UUID.randomUUID());
        Created first = book(token, CatalogStub.SEAT_1);
        Created second = book(token, CatalogStub.SEAT_2);
        jdbc.update("UPDATE bookings SET expires_at = now() - interval '1 minute'");
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        bookingExpiryJob.pauseAfterLockForTest(() -> {
            locked.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("the lock was not released");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
        });
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<List<UUID>> held = pool.submit(bookingExpiryJob::expireBatch);
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            List<UUID> skipped = bookingExpiryJob.expireBatch();
            release.countDown();
            List<UUID> expired = held.get(10, TimeUnit.SECONDS);
            assertThat(skipped).isEmpty();
            assertThat(expired).containsExactlyInAnyOrder(first.bookingId(), second.bookingId());
        } finally {
            release.countDown();
            bookingExpiryJob.pauseAfterLockForTest(null);
            pool.shutdownNow();
        }
        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM bookings WHERE status = 'EXPIRED'", Integer.class);
        assertThat(rows).isEqualTo(2);
        assertThat(bookingExpiryJob.expireBatch()).isEmpty();
    }

    @Test
    void aDownPaymentServiceReleasesTheSeats() throws Exception {
        payments.down(true);
        String token = token(UUID.randomUUID());
        String holdId = hold(token, CatalogStub.SEAT_4);
        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holdId\":\"" + holdId + "\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Payment service is unavailable"));
        Integer cancelled = jdbc.queryForObject(
                "SELECT count(*) FROM bookings WHERE status = 'CANCELLED'", Integer.class);
        assertThat(cancelled).isEqualTo(1);
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[3].status").value("AVAILABLE"));
    }

    @Test
    void theSamePaymentEventConfirmsOnce() throws Exception {
        String token = token(UUID.randomUUID());
        Created created = book(token, CatalogStub.SEAT_1);
        PaymentSucceeded event = PaymentSucceeded.of(created.paymentId(), created.bookingId(), 20000, "INR");
        String payload = jsonMapper.writeValueAsString(event);
        kafka.send("payment.events", created.bookingId().toString(), payload).get(10, TimeUnit.SECONDS);
        awaitStatus(created.bookingId(), "CONFIRMED");
        await().atMost(Duration.ofSeconds(10)).until(() -> confirmedEvents(created.bookingId()) == 1);
        kafka.send("payment.events", created.bookingId().toString(), payload).get(10, TimeUnit.SECONDS);
        await().pollDelay(Duration.ofMillis(800)).atMost(Duration.ofSeconds(5)).until(() ->
                processed(event.eventId()) == 1 && confirmedEvents(created.bookingId()) == 1);
        assertThat(statusOf(created.bookingId())).isEqualTo("CONFIRMED");
    }

    @Test
    void aPoisonMessageGoesToTheDeadLetterTopicAndTheConsumerContinues() throws Exception {
        String token = token(UUID.randomUUID());
        Created created = book(token, CatalogStub.SEAT_2);
        kafka.send("payment.events", created.bookingId().toString(), "not-json").get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(15)).until(() ->
                messages("payment.events.DLT", created.bookingId().toString()).contains("not-json"));
        publish(created.bookingId(), created.paymentId(), "SUCCEEDED");
        awaitStatus(created.bookingId(), "CONFIRMED");
    }

    @Test
    void aSignedTicketChecksInOnce() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = token(userId);
        Created created = book(token, CatalogStub.SEAT_3);
        mockMvc.perform(get("/api/v1/bookings/{id}/ticket.png", created.bookingId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ticket is not ready"));
        publish(created.bookingId(), created.paymentId(), "SUCCEEDED");
        awaitStatus(created.bookingId(), "CONFIRMED");

        String ticket = jdbc.queryForObject(
                "SELECT ticket_token FROM bookings WHERE id = ?", String.class, created.bookingId());
        TicketClaims claims = ticketTokens.verify(ticket);
        assertThat(claims.seats()).containsExactly("A-3");
        mockMvc.perform(post("/api/v1/tickets/check-in")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketToken\":\"" + tamperedSeat(ticket) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Ticket signature is not valid"));
        mockMvc.perform(post("/api/v1/tickets/check-in")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketToken\":\"" + ticket + "bad\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/bookings/{id}/ticket.png", created.bookingId())
                        .header("Authorization", "Bearer " + token(UUID.randomUUID())))
                .andExpect(status().isNotFound());
        byte[] png = mockMvc.perform(get("/api/v1/bookings/{id}/ticket.png", created.bookingId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentType(MediaType.IMAGE_PNG))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');

        mockMvc.perform(post("/api/v1/tickets/check-in")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketToken\":\"" + ticket + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("This ticket is not for today"));
        jdbc.update("UPDATE bookings SET show_start_time = now() WHERE id = ?", created.bookingId());
        mockMvc.perform(post("/api/v1/tickets/check-in")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketToken\":\"" + ticket + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(created.bookingId().toString()));
        mockMvc.perform(post("/api/v1/tickets/check-in")
                        .header("Authorization", "Bearer " + token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketToken\":\"" + ticket + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("already used"));
    }

    private Created book(String token, UUID seatId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holdId\":\"" + hold(token, seatId) + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.payment.checkoutUrl").isNotEmpty())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return new Created(
                UUID.fromString(JsonPath.read(body, "$.bookingId")),
                UUID.fromString(JsonPath.read(body, "$.payment.paymentId")));
    }

    private void publish(UUID bookingId, UUID paymentId, String status) throws Exception {
        Object event = "FAILED".equals(status)
                ? PaymentFailed.of(paymentId, bookingId, 20000, "INR")
                : PaymentSucceeded.of(paymentId, bookingId, 20000, "INR");
        kafka.send("payment.events", bookingId.toString(), jsonMapper.writeValueAsString(event))
                .get(10, TimeUnit.SECONDS);
    }

    private void awaitStatus(UUID bookingId, String expected) {
        await().atMost(Duration.ofSeconds(15)).until(() -> expected.equals(statusOf(bookingId)));
    }

    private int confirmedEvents(UUID bookingId) {
        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM outbox_events WHERE event_type = 'BookingConfirmed' AND aggregate_id = ?",
                Integer.class, bookingId);
        return rows == null ? 0 : rows;
    }

    private int processed(UUID eventId) {
        Integer rows = jdbc.queryForObject(
                "SELECT count(*) FROM processed_events WHERE event_id = ?", Integer.class, eventId);
        return rows == null ? 0 : rows;
    }

    private java.util.List<String> messages(String topic, String key) {
        java.util.Properties props = new java.util.Properties();
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, SharedKafka.KAFKA.getBootstrapServers());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringDeserializer.class);
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, org.apache.kafka.common.serialization.StringDeserializer.class);
        java.util.List<String> found = new java.util.ArrayList<>();
        try (org.apache.kafka.clients.consumer.KafkaConsumer<String, String> consumer =
                new org.apache.kafka.clients.consumer.KafkaConsumer<>(props)) {
            consumer.subscribe(java.util.List.of(topic));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (System.nanoTime() < deadline && found.isEmpty()) {
                for (org.apache.kafka.clients.consumer.ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(200))) {
                    if (key.equals(record.key())) {
                        found.add(record.value());
                    }
                }
            }
        }
        return found;
    }

    private static String tamperedSeat(String token) {
        String[] parts = token.split("\\.", -1);
        String json = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8).replace("A-3", "Z-9");
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return payload + "." + parts[1];
    }

    private String hold(String token, UUID seatId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatIds\":[\"" + seatId + "\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.holdId");
    }

    private String statusOf(UUID bookingId) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    private static String token(UUID userId) {
        return token(userId, "USER");
    }

    private static String token(UUID userId, String role) {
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
                .claim("roles", List.of(role))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private record Created(UUID bookingId, UUID paymentId) {
    }
}

package com.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.redis.testcontainers.RedisContainer;
import com.ticketbooking.booking.booking.BookingExpiryJob;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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

    @BeforeEach
    void clean() {
        bookingExpiryJob.pauseAfterLockForTest(null);
        jdbc.update("DELETE FROM booking_seats");
        jdbc.update("DELETE FROM bookings");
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
        paymentResult(created.bookingId(), created.paymentId(), "SUCCEEDED");
        paymentResult(created.bookingId(), created.paymentId(), "SUCCEEDED");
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
        paymentResult(created.bookingId(), created.paymentId(), "FAILED");
        paymentResult(created.bookingId(), created.paymentId(), "FAILED");
        assertThat(statusOf(created.bookingId())).isEqualTo("CANCELLED");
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
        paymentResult(created.bookingId(), created.paymentId(), "SUCCEEDED");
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

    private void paymentResult(UUID bookingId, UUID paymentId, String status) throws Exception {
        mockMvc.perform(post("/internal/bookings/{id}/payment-result", bookingId)
                        .header("X-Internal-Api-Key", "test-internal-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":\"" + paymentId + "\",\"status\":\"" + status + "\"}"))
                .andExpect(status().isNoContent());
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

    private record Created(UUID bookingId, UUID paymentId) {
    }
}

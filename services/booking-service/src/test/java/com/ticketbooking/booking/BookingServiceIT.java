package com.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.ticketbooking.events.PaymentSucceeded;
import com.redis.testcontainers.RedisContainer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.time.Duration;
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
import org.springframework.dao.DataIntegrityViolationException;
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
class BookingServiceIT {

    private static final String SECRET = "test-only-secret-must-be-32-bytes-min";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    @ServiceConnection
    static final RedisContainer redis = new RedisContainer("redis:8.12.2");

    private static CatalogStub stub;
    private static PaymentStub payments;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) throws Exception {
        if (stub == null) {
            stub = new CatalogStub();
        }
        if (payments == null) {
            payments = new PaymentStub();
        }
        registry.add("app.catalog.base-url", stub::baseUrl);
        registry.add("app.payment.base-url", payments::baseUrl);
        SharedKafka.register(registry);
    }

    @AfterAll
    static void stopStub() {
        if (stub != null) {
            stub.stop();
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
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM booking_seats");
        jdbc.update("DELETE FROM bookings");
        jdbc.update("DELETE FROM processed_events");
        jdbc.update("DELETE FROM outbox_events");
        flushRedis();
        stub.down(false);
        stub.startInFuture();
        payments.down(false);
    }

    @Test
    void fiftyUsersCannotHoldTheSameSeat() throws Exception {
        for (int round = 1; round <= 20; round++) {
            flushRedis();
            ExecutorService pool = Executors.newFixedThreadPool(50);
            CountDownLatch ready = new CountDownLatch(50);
            CountDownLatch start = new CountDownLatch(1);
            List<Integer> codes = Collections.synchronizedList(new ArrayList<>());
            try {
                for (int i = 0; i < 50; i++) {
                    String token = token(UUID.randomUUID());
                    pool.submit(() -> {
                        ready.countDown();
                        try {
                            if (!start.await(15, TimeUnit.SECONDS)) {
                                codes.add(0);
                                return;
                            }
                            MvcResult result = mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                                            .header("Authorization", "Bearer " + token)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(seats(CatalogStub.SEAT_1)))
                                    .andReturn();
                            codes.add(result.getResponse().getStatus());
                        } catch (Exception exception) {
                            codes.add(0);
                        }
                    });
                }
                assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
                start.countDown();
            } finally {
                pool.shutdown();
            }
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
            long wins = codes.stream().filter(code -> code == 201).count();
            long losses = codes.stream().filter(code -> code == 409).count();
            System.out.println("concurrency round " + round + ": wins=" + wins + " conflicts=" + losses);
            assertThat(wins).as("round %s wins %s", round, codes).isEqualTo(1);
            assertThat(losses).as("round %s losses %s", round, codes).isEqualTo(49);
        }
    }

    @Test
    void overlappingHoldIsAllOrNothing() throws Exception {
        String userA = token(UUID.randomUUID());
        String userB = token(UUID.randomUUID());
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + userA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_1, CatalogStub.SEAT_2, CatalogStub.SEAT_3)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + userB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_3, CatalogStub.SEAT_4)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.takenSeatIds[0]").value(CatalogStub.SEAT_3.toString()));

        assertThat(redisTemplate.opsForValue().get("hold:" + CatalogStub.SHOW_ID + ":" + CatalogStub.SEAT_4)).isNull();
        assertThat(redisTemplate.opsForValue().get("hold:" + CatalogStub.SHOW_ID + ":" + CatalogStub.SEAT_1)).isNotNull();
    }

    @Test
    void confirmingTheSameHoldOnceCreatesOneBooking() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = token(userId);
        String holdId = hold(token, CatalogStub.SEAT_1);
        UUID key = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch ready = new CountDownLatch(20);
        CountDownLatch start = new CountDownLatch(1);
        List<String> ids = Collections.synchronizedList(new ArrayList<>());
        List<Integer> codes = Collections.synchronizedList(new ArrayList<>());
        try {
            for (int i = 0; i < 20; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        if (!start.await(15, TimeUnit.SECONDS)) {
                            codes.add(0);
                            return;
                        }
                        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                                        .header("Authorization", "Bearer " + token)
                                        .header("Idempotency-Key", key.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"holdId\":\"" + holdId + "\"}"))
                                .andReturn();
                        codes.add(result.getResponse().getStatus());
                        if (result.getResponse().getStatus() == 200 || result.getResponse().getStatus() == 201) {
                            ids.add(JsonPath.read(result.getResponse().getContentAsString(), "$.bookingId"));
                        }
                    } catch (Exception exception) {
                        codes.add(0);
                    }
                });
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();
        } finally {
            pool.shutdown();
        }
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        assertThat(codes).allMatch(code -> code == 200 || code == 201);
        assertThat(ids).hasSize(20);
        assertThat(ids).containsOnly(ids.getFirst());
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM bookings", Integer.class);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void databaseRejectsASecondActiveSeat() {
        UUID showId = CatalogStub.SHOW_ID;
        UUID seatId = CatalogStub.SEAT_1;
        UUID first = UUID.fromString("10000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("10000000-0000-0000-0000-000000000002");
        insertBooking(first, UUID.randomUUID(), showId);
        insertBooking(second, UUID.randomUUID(), showId);
        insertSeat(first, showId, seatId);
        assertThatThrownBy(() -> insertSeat(second, showId, seatId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyTheOwnerReleasesAndANewerHoldSurvives() throws Exception {
        UUID owner = UUID.randomUUID();
        String ownerToken = token(owner);
        String other = token(UUID.randomUUID());
        String holdId = hold(ownerToken, CatalogStub.SEAT_1);
        mockMvc.perform(delete("/api/v1/holds/{id}", holdId).header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
        assertThat(redisTemplate.opsForValue().get(seatKey(CatalogStub.SEAT_1))).isEqualTo(holdId);

        String newer = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(seatKey(CatalogStub.SEAT_1), newer);
        mockMvc.perform(delete("/api/v1/holds/{id}", holdId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
        assertThat(redisTemplate.opsForValue().get(seatKey(CatalogStub.SEAT_1))).isEqualTo(newer);
    }

    @Test
    void cancelFreesSeatsAndAStartedShowCannotBeCancelled() throws Exception {
        String token = token(UUID.randomUUID());
        String holdId = hold(token, CatalogStub.SEAT_2);
        MvcResult created = confirmResult(token, holdId);
        String bookingId = JsonPath.read(created.getResponse().getContentAsString(), "$.bookingId");
        String paymentId = JsonPath.read(created.getResponse().getContentAsString(), "$.payment.paymentId");
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seats[1].seatId").value(CatalogStub.SEAT_2.toString()))
                .andExpect(jsonPath("$.seats[1].status").value("HELD"));
        succeed(bookingId, paymentId);
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[1].status").value("BOOKED"));
        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", bookingId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(get("/api/v1/shows/{showId}/availability", CatalogStub.SHOW_ID))
                .andExpect(jsonPath("$.seats[1].status").value("AVAILABLE"));

        String secondHold = hold(token, CatalogStub.SEAT_3);
        String secondBooking = confirm(token, secondHold);
        stub.alreadyStarted();
        mockMvc.perform(post("/api/v1/bookings/{id}/cancel", secondBooking).header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The show has already started"));
    }

    @Test
    void missingShowIs404AndADownCatalogIs503() throws Exception {
        String token = token(UUID.randomUUID());
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_1)))
                .andExpect(status().isNotFound());
        stub.down(true);
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_1)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Catalog is unavailable"));
    }

    @Test
    void missingTokenIs401AndSomeoneElsesBookingIs404() throws Exception {
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_1)))
                .andExpect(status().isUnauthorized());
        String owner = token(UUID.randomUUID());
        String bookingId = confirm(owner, hold(owner, CatalogStub.SEAT_1));
        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).header("Authorization", "Bearer " + token(UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Booking not found"));
    }

    private void flushRedis() {
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    private String hold(String token, UUID... seatIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(seatIds)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.holdId");
    }

    private String confirm(String token, String holdId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holdId\":\"" + holdId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.bookingId");
    }

    private MvcResult confirmResult(String token, String holdId) throws Exception {
        return mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"holdId\":\"" + holdId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn();
    }

    private void succeed(String bookingId, String paymentId) throws Exception {
        UUID id = UUID.fromString(bookingId);
        PaymentSucceeded event = PaymentSucceeded.of(UUID.fromString(paymentId), id, 20000, "INR");
        kafka.send("payment.events", bookingId, jsonMapper.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(15)).until(() ->
                "CONFIRMED".equals(jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, id)));
    }

    private void insertBooking(UUID id, UUID userId, UUID showId) {
        jdbc.update("""
                INSERT INTO bookings (
                    id, user_id, show_id, status, total_amount, idempotency_key, created_at, updated_at, version,
                    user_email, event_title, venue_name, screen_name, show_start_time)
                VALUES (?, ?, ?, 'CONFIRMED', 200.00, ?, now(), now(), 0,
                    'user@example.com', 'The Last Screening', 'Plaza', 'Screen 1', now())
                """, id, userId, showId, UUID.randomUUID());
    }

    private void insertSeat(UUID booking, UUID showId, UUID seatId) {
        jdbc.update("""
                INSERT INTO booking_seats (booking_id, show_id, seat_id, seat_label, seat_type, price)
                VALUES (?, ?, ?, 'A-1', 'REGULAR', 200.00)
                """, booking, showId, seatId);
    }

    private static String seatKey(UUID seatId) {
        return "hold:" + CatalogStub.SHOW_ID + ":" + seatId;
    }

    private static String seats(UUID... seatIds) {
        StringBuilder body = new StringBuilder("{\"seatIds\":[");
        for (int i = 0; i < seatIds.length; i++) {
            if (i > 0) {
                body.append(',');
            }
            body.append('"').append(seatIds[i]).append('"');
        }
        return body.append("]}").toString();
    }

    private static String token(UUID userId) {
        SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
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

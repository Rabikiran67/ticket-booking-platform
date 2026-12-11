package com.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.redis.testcontainers.RedisContainer;
import com.ticketbooking.booking.realtime.SeatUpdateFanout;
import com.ticketbooking.booking.realtime.SeatUpdateMessage;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class SeatUpdatesIT {

    private static final String SECRET = "test-only-secret-must-be-32-bytes-min";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    @ServiceConnection
    static final RedisContainer redis = new RedisContainer("redis:8.12.2")
            .withCommand("redis-server", "--notify-keyspace-events", "Ex");

    private static CatalogStub stub;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) throws Exception {
        if (stub == null) {
            stub = new CatalogStub();
        }
        registry.add("app.catalog.base-url", stub::baseUrl);
        registry.add("app.hold.ttl", () -> "PT2S");
        SharedKafka.register(registry);
    }

    @AfterAll
    static void stopStub() {
        if (stub != null) {
            stub.stop();
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private WebSocketStompClient stompClient;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM booking_seats");
        jdbc.update("DELETE FROM bookings");
        jdbc.update("DELETE FROM processed_events");
        jdbc.update("DELETE FROM outbox_events");
        redisTemplate.execute((RedisCallback<Object>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
        stub.startInFuture();
        stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new ByteArrayMessageConverter());
    }

    @Test
    void holdAndReleaseArePushedToSubscribers() throws Exception {
        BlockingQueue<SeatUpdateMessage> messages = subscribe();
        UUID userId = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + token(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_1)))
                .andExpect(status().isCreated());
        SeatUpdateMessage held = awaitStatus(messages, "HELD");
        assertThat(held.changes()).anyMatch(change -> change.seatId().equals(CatalogStub.SEAT_1));

        String holdId = redisTemplate.opsForValue().get("userhold:" + userId + ":" + CatalogStub.SHOW_ID);
        mockMvc.perform(delete("/api/v1/holds/{holdId}", holdId)
                        .header("Authorization", "Bearer " + token(userId)))
                .andExpect(status().isNoContent());
        SeatUpdateMessage available = awaitStatus(messages, "AVAILABLE");
        assertThat(available.changes()).anyMatch(change -> change.seatId().equals(CatalogStub.SEAT_1));
    }

    @Test
    void expiredHoldBecomesAvailable() throws Exception {
        BlockingQueue<SeatUpdateMessage> messages = subscribe();
        mockMvc.perform(post("/api/v1/shows/{showId}/holds", CatalogStub.SHOW_ID)
                        .header("Authorization", "Bearer " + token(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(seats(CatalogStub.SEAT_2)))
                .andExpect(status().isCreated());
        awaitStatus(messages, "HELD");
        SeatUpdateMessage available = awaitStatus(messages, "AVAILABLE");
        assertThat(available.changes()).anyMatch(change -> change.seatId().equals(CatalogStub.SEAT_2));
    }

    @Test
    void aMessageFromAnotherInstanceReachesTheSubscriber() throws Exception {
        BlockingQueue<SeatUpdateMessage> messages = subscribe();
        SeatUpdateMessage published = new SeatUpdateMessage(
                CatalogStub.SHOW_ID,
                List.of(new com.ticketbooking.booking.realtime.SeatChange(CatalogStub.SEAT_3, "BOOKED")),
                Instant.parse("2026-12-10T18:00:00Z"));
        redisTemplate.convertAndSend(SeatUpdateFanout.CHANNEL, jsonMapper.writeValueAsString(published));
        SeatUpdateMessage received = messages.poll(10, TimeUnit.SECONDS);
        assertThat(received).isNotNull();
        assertThat(received.changes()).anyMatch(change ->
                change.seatId().equals(CatalogStub.SEAT_3) && "BOOKED".equals(change.status()));
    }

    private BlockingQueue<SeatUpdateMessage> subscribe() throws Exception {
        BlockingQueue<SeatUpdateMessage> messages = new LinkedBlockingQueue<>();
        StompSession session = stompClient
                .connectAsync("ws://127.0.0.1:" + port + "/ws", new StompSessionHandlerAdapter() {})
                .get(10, TimeUnit.SECONDS);
        StompHeaders headers = new StompHeaders();
        headers.setDestination("/topic/shows/" + CatalogStub.SHOW_ID + "/seats");
        session.subscribe(headers, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                String json = payload instanceof byte[] bytes
                        ? new String(bytes, StandardCharsets.UTF_8)
                        : String.valueOf(payload);
                messages.add(jsonMapper.readValue(json, SeatUpdateMessage.class));
            }
        });
        Thread.sleep(300);
        return messages;
    }

    private static SeatUpdateMessage awaitStatus(BlockingQueue<SeatUpdateMessage> messages, String status)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < deadline) {
            SeatUpdateMessage message = messages.poll(1, TimeUnit.SECONDS);
            if (message != null && message.changes().stream().anyMatch(change -> status.equals(change.status()))) {
                return message;
            }
        }
        throw new AssertionError("No " + status + " seat update arrived");
    }

    private static String seats(UUID seatId) {
        return "{\"seatIds\":[\"" + seatId + "\"]}";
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

package com.ticketbooking.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import com.ticketbooking.events.BookingConfirmed;
import com.ticketbooking.events.SeatLine;
import jakarta.mail.BodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
class NotificationServiceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    private static GreenMail mail;

    @DynamicPropertySource
    static void broker(DynamicPropertyRegistry registry) {
        if (mail == null) {
            mail = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
            mail.start();
        }
        SharedKafka.register(registry);
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", () -> mail.getSmtp().getPort());
    }

    @AfterAll
    static void stopMail() {
        if (mail != null) {
            mail.stop();
        }
    }

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() throws Exception {
        jdbc.update("DELETE FROM notifications");
        mail.purgeEmailFromAllMailboxes();
    }

    @Test
    void aConfirmedBookingIsEmailedOnce() throws Exception {
        UUID bookingId = UUID.randomUUID();
        BookingConfirmed event = BookingConfirmed.of(
                bookingId,
                UUID.randomUUID(),
                "ada@example.com",
                UUID.randomUUID(),
                "The Last Screening",
                "Plaza",
                "Screen 1",
                OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                List.of(new SeatLine("A-1", "REGULAR", new BigDecimal("200.00"))),
                new BigDecimal("200.00"),
                "signed-ticket-token");
        String payload = jsonMapper.writeValueAsString(event);
        kafka.send("booking.events", bookingId.toString(), payload).get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(15)).until(() -> mail.getReceivedMessages().length == 1 && count() == 1);
        MimeMessage message = mail.getReceivedMessages()[0];
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("ada@example.com");
        assertThat(message.getSubject()).isEqualTo("Your ticket");
        assertThat(attachment(message, "ticket-" + bookingId + ".png")).isTrue();
        assertThat(count()).isEqualTo(1);

        kafka.send("booking.events", bookingId.toString(), payload).get(10, TimeUnit.SECONDS);
        await().pollDelay(Duration.ofMillis(800)).atMost(Duration.ofSeconds(5))
                .until(() -> mail.getReceivedMessages().length == 1 && count() == 1);
    }

    private int count() {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM notifications", Integer.class);
        return rows == null ? 0 : rows;
    }

    private static boolean attachment(MimeMessage message, String name) throws Exception {
        Object content = message.getContent();
        if (!(content instanceof MimeMultipart multipart)) {
            return false;
        }
        for (int i = 0; i < multipart.getCount(); i++) {
            BodyPart part = multipart.getBodyPart(i);
            if (name.equals(part.getFileName())) {
                return true;
            }
        }
        return false;
    }
}

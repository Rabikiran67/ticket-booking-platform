package com.ticketbooking.booking.ticket;

import com.ticketbooking.booking.booking.Booking;
import com.ticketbooking.booking.common.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class TicketTokens {

    private final TicketProperties properties;
    private final JsonMapper jsonMapper;

    public TicketTokens(TicketProperties properties, JsonMapper jsonMapper) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    public String sign(Booking booking) {
        ListSeats seats = new ListSeats(booking.getSeats().stream()
                .filter(seat -> seat.getReleasedAt() == null)
                .map(seat -> seat.getSeatLabel())
                .toList());
        TicketClaims claims = new TicketClaims(
                booking.getId(),
                booking.getShowId(),
                seats.labels(),
                OffsetDateTime.now(ZoneOffset.UTC));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(jsonMapper.writeValueAsBytes(claims));
        String signature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(hmac(payload.getBytes(StandardCharsets.UTF_8)));
        return payload + "." + signature;
    }

    public TicketClaims verify(String token) {
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Ticket signature is not valid");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new BadRequestException("Ticket signature is not valid");
        }
        byte[] expected = hmac(parts[0].getBytes(StandardCharsets.UTF_8));
        byte[] actual;
        try {
            actual = Base64.getUrlDecoder().decode(parts[1]);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("Ticket signature is not valid");
        }
        if (actual.length != expected.length || !MessageDigest.isEqual(expected, actual)) {
            throw new BadRequestException("Ticket signature is not valid");
        }
        try {
            return jsonMapper.readValue(Base64.getUrlDecoder().decode(parts[0]), TicketClaims.class);
        } catch (RuntimeException exception) {
            throw new BadRequestException("Ticket signature is not valid");
        }
    }

    private byte[] hmac(byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.signingSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(payload);
        } catch (Exception exception) {
            throw new IllegalStateException("HMAC-SHA256 is not available", exception);
        }
    }

    private record ListSeats(java.util.List<String> labels) {
    }
}

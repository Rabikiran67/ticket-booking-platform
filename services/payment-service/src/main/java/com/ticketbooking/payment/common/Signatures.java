package com.ticketbooking.payment.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class Signatures {

    private Signatures() {
    }

    public static String hmacSha256Hex(String secret, byte[] body) {
        return HexFormat.of().formatHex(hmac(secret, body));
    }

    public static boolean hmacMatches(String secret, byte[] body, String providedHex) {
        byte[] expected = hmac(secret, body);
        byte[] actual;
        try {
            actual = providedHex == null || providedHex.isBlank()
                    ? new byte[0]
                    : HexFormat.of().parseHex(providedHex.trim());
        } catch (IllegalArgumentException exception) {
            actual = new byte[0];
        }
        boolean sameLength = actual.length == expected.length;
        if (!sameLength) {
            actual = new byte[expected.length];
        }
        return sameLength & MessageDigest.isEqual(expected, actual);
    }

    public static boolean constantTimeEquals(String expected, String provided) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] providedBytes = provided == null ? new byte[0] : provided.getBytes(StandardCharsets.UTF_8);
        boolean sameLength = providedBytes.length == expectedBytes.length;
        byte[] actual = Arrays.copyOf(providedBytes, expectedBytes.length);
        return sameLength & MessageDigest.isEqual(expectedBytes, actual);
    }

    private static byte[] hmac(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(body);
        } catch (Exception exception) {
            throw new IllegalStateException("HMAC-SHA256 is not available", exception);
        }
    }
}

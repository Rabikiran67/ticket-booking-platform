package com.ticketbooking.booking.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

public final class Signatures {

    private Signatures() {
    }

    public static boolean constantTimeEquals(String expected, String provided) {
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] providedBytes = provided == null ? new byte[0] : provided.getBytes(StandardCharsets.UTF_8);
        boolean sameLength = providedBytes.length == expectedBytes.length;
        byte[] actual = Arrays.copyOf(providedBytes, expectedBytes.length);
        return sameLength & MessageDigest.isEqual(expectedBytes, actual);
    }
}

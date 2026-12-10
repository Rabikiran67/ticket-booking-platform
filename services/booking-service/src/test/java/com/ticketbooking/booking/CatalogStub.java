package com.ticketbooking.booking;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

final class CatalogStub {

    static final UUID SHOW_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    static final UUID SEAT_1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID SEAT_2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    static final UUID SEAT_3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    static final UUID SEAT_4 = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private final HttpServer server;
    private volatile boolean down;
    private volatile OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(2);

    CatalogStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/shows/", exchange -> {
            try {
                if (down) {
                    send(exchange, 500, "{\"detail\":\"down\"}");
                    return;
                }
                String path = exchange.getRequestURI().getPath();
                String rest = path.substring("/api/v1/shows/".length());
                boolean seats = rest.endsWith("/seats");
                String id = seats ? rest.substring(0, rest.length() - "/seats".length()) : rest;
                if (!SHOW_ID.toString().equals(id)) {
                    send(exchange, 404, "{\"detail\":\"Show not found\"}");
                    return;
                }
                send(exchange, 200, seats ? seatsJson() : showJson());
            } finally {
                exchange.close();
            }
        });
        server.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void down(boolean down) {
        this.down = down;
    }

    void startInFuture() {
        this.start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(2);
    }

    void alreadyStarted() {
        this.start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);
    }

    void stop() {
        server.stop(0);
    }

    private String showJson() {
        String startText = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(start);
        String endText = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(start.plusHours(3));
        return """
                {"id":"%s","startTime":"%s","endTime":"%s","status":"SCHEDULED","event":{"id":"00000000-0000-0000-0000-0000000000bb","title":"The Last Screening"},"venueName":"Plaza","screenName":"Screen 1","prices":[{"seatType":"REGULAR","price":200.00}]}
                """.formatted(SHOW_ID, startText, endText);
    }

    private String seatsJson() {
        return """
                {"showId":"%s","screenName":"Screen 1","rows":[{"rowLabel":"A","seats":[
                {"id":"%s","seatNumber":1,"seatType":"REGULAR","price":200.00},
                {"id":"%s","seatNumber":2,"seatType":"REGULAR","price":200.00},
                {"id":"%s","seatNumber":3,"seatType":"REGULAR","price":200.00},
                {"id":"%s","seatNumber":4,"seatType":"REGULAR","price":200.00}
                ]}]}
                """.formatted(SHOW_ID, SEAT_1, SEAT_2, SEAT_3, SEAT_4);
    }

    private static void send(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}

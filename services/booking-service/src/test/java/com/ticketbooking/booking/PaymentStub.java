package com.ticketbooking.booking;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PaymentStub {

    private static final Pattern BOOKING_ID = Pattern.compile("\"bookingId\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpServer server;
    private final ConcurrentHashMap<String, String> payments = new ConcurrentHashMap<>();
    private final List<String> refunds = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean down;

    PaymentStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/payments", this::handle);
        server.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void down(boolean down) {
        this.down = down;
    }

    List<String> refunds() {
        return List.copyOf(refunds);
    }

    void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (!"test-internal-key".equals(exchange.getRequestHeaders().getFirst("X-Internal-Api-Key"))) {
                send(exchange, 401, "{\"detail\":\"Invalid internal API key\"}");
                return;
            }
            if (down) {
                send(exchange, 500, "{\"detail\":\"down\"}");
                return;
            }
            if (path.endsWith("/refund")) {
                String paymentId = path.substring("/internal/payments/".length(), path.length() - "/refund".length());
                refunds.add(paymentId);
                send(exchange, 200, "{\"refundId\":\"" + UUID.randomUUID() + "\",\"paymentId\":\"" + paymentId
                        + "\",\"status\":\"REFUND_PENDING\"}");
                return;
            }
            Matcher matcher = BOOKING_ID.matcher(body);
            if (!matcher.find()) {
                send(exchange, 400, "{\"detail\":\"bookingId is required\"}");
                return;
            }
            String bookingId = matcher.group(1);
            String paymentId = payments.computeIfAbsent(bookingId, ignored -> UUID.randomUUID().toString());
            send(exchange, 201, """
                    {"paymentId":"%s","gatewayOrderId":"order_test","checkoutUrl":"http://127.0.0.1/mock-gateway/orders/order_test/pay","status":"CREATED"}
                    """.formatted(paymentId));
        } finally {
            exchange.close();
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}

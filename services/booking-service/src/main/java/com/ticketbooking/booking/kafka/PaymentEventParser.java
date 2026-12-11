package com.ticketbooking.booking.kafka;

import com.ticketbooking.events.PaymentFailed;
import com.ticketbooking.events.PaymentSucceeded;
import com.ticketbooking.events.RefundSucceeded;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentEventParser {

    private final JsonMapper jsonMapper;

    public PaymentEventParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public Object parse(String payload) {
        JsonNode node;
        try {
            node = jsonMapper.readTree(payload);
        } catch (RuntimeException exception) {
            throw new PoisonMessageException("Payment event is not JSON", exception);
        }
        if (node == null || !node.isObject()) {
            throw new PoisonMessageException("Payment event is not a JSON object");
        }
        int version = node.path("version").asInt(-1);
        if (version != 1) {
            throw new PoisonMessageException("Unknown payment event version " + version);
        }
        String type = node.path("eventType").asString("");
        try {
            return switch (type) {
                case "PaymentSucceeded" -> jsonMapper.treeToValue(node, PaymentSucceeded.class);
                case "PaymentFailed" -> jsonMapper.treeToValue(node, PaymentFailed.class);
                case "RefundSucceeded" -> jsonMapper.treeToValue(node, RefundSucceeded.class);
                default -> throw new PoisonMessageException("Unknown payment event type " + type);
            };
        } catch (PoisonMessageException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new PoisonMessageException("Payment event body is not valid", exception);
        }
    }
}

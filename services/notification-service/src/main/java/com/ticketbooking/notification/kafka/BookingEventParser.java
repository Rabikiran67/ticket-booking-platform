package com.ticketbooking.notification.kafka;

import com.ticketbooking.events.BookingCancelled;
import com.ticketbooking.events.BookingConfirmed;
import com.ticketbooking.events.BookingExpired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class BookingEventParser {

    private final JsonMapper jsonMapper;

    public BookingEventParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public Object parse(String payload) {
        JsonNode node;
        try {
            node = jsonMapper.readTree(payload);
        } catch (RuntimeException exception) {
            throw new PoisonMessageException("Booking event is not JSON", exception);
        }
        if (node == null || !node.isObject()) {
            throw new PoisonMessageException("Booking event is not a JSON object");
        }
        int version = node.path("version").asInt(-1);
        if (version != 1) {
            throw new PoisonMessageException("Unknown booking event version " + version);
        }
        String type = node.path("eventType").asString("");
        try {
            return switch (type) {
                case "BookingConfirmed" -> jsonMapper.treeToValue(node, BookingConfirmed.class);
                case "BookingCancelled" -> jsonMapper.treeToValue(node, BookingCancelled.class);
                case "BookingExpired" -> jsonMapper.treeToValue(node, BookingExpired.class);
                default -> throw new PoisonMessageException("Unknown booking event type " + type);
            };
        } catch (PoisonMessageException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new PoisonMessageException("Booking event body is not valid", exception);
        }
    }
}

package com.ticketbooking.booking.realtime;

import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SeatUpdateSubscriber implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(SeatUpdateSubscriber.class);

    private final SimpMessagingTemplate messaging;
    private final JsonMapper jsonMapper;

    public SeatUpdateSubscriber(SimpMessagingTemplate messaging, JsonMapper jsonMapper) {
        this.messaging = messaging;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String json = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            SeatUpdateMessage update = jsonMapper.readValue(json, SeatUpdateMessage.class);
            if (update.showId() == null || update.changes() == null || update.changes().isEmpty()) {
                return;
            }
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            messaging.convertAndSend("/topic/shows/" + update.showId() + "/seats", body);
        } catch (RuntimeException exception) {
            log.warn("Seat update was not forwarded: {}", json, exception);
        }
    }
}

package com.ticketbooking.notification.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopics {

    public static final String BOOKING_EVENTS = "booking.events";
    public static final String BOOKING_EVENTS_DLT = "booking.events.DLT";

    @Bean
    NewTopic bookingEvents() {
        return TopicBuilder.name(BOOKING_EVENTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic bookingEventsDlt() {
        return TopicBuilder.name(BOOKING_EVENTS_DLT).partitions(3).replicas(1).build();
    }
}

package com.ticketbooking.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.catalog.event.EventResponses.EventDetails;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;

class CacheJsonRoundTripTest {

    @Test
    void eventDetailsRoundTrips() {
        PolymorphicTypeValidator types = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.ticketbooking.catalog")
                .allowIfSubType("java.")
                .build();
        GenericJacksonJsonRedisSerializer json = GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(types)
                .customize(builder -> builder
                        .activateDefaultTypingAsProperty(types, DefaultTyping.NON_FINAL_AND_RECORDS, "@class")
                        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false))
                .build();
        EventDetails details = new EventDetails(
                UUID.randomUUID(), "Title", "Desc", "MOVIE", "English", 100, "U",
                LocalDate.of(2026, 1, 1), null,
                OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC),
                OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC));
        Object back = json.deserialize(json.serialize(details));
        assertThat(back).isInstanceOf(EventDetails.class);
        assertThat(((EventDetails) back).title()).isEqualTo("Title");
    }
}

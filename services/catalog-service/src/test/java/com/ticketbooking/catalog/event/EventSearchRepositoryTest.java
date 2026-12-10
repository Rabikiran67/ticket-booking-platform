package com.ticketbooking.catalog.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.catalog.show.Show;
import com.ticketbooking.catalog.show.ShowRepository;
import com.ticketbooking.catalog.venue.Screen;
import com.ticketbooking.catalog.venue.ScreenRepository;
import com.ticketbooking.catalog.venue.Venue;
import com.ticketbooking.catalog.venue.VenueRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(FlywayAutoConfiguration.class)
@Testcontainers
class EventSearchRepositoryTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private ScreenRepository screenRepository;

    @Autowired
    private ShowRepository showRepository;

    @Test
    void filtersByCityCategoryDateAndTitle() {
        Event monsoon = saveEvent("Monsoon Express", EventCategory.MOVIE);
        Event derby = saveEvent("Derby Night", EventCategory.SPORTS);
        Screen bengaluru = screenIn("Bengaluru");
        Screen mumbai = screenIn("Mumbai");
        OffsetDateTime showTime = LocalDate.now(ZoneOffset.UTC).plusDays(2).atTime(18, 0).atOffset(ZoneOffset.UTC);
        showRepository.save(new Show(monsoon, bengaluru, showTime, showTime.plusHours(3)));
        showRepository.save(new Show(derby, mumbai, showTime, showTime.plusHours(3)));

        var byCity = eventRepository.findAll(
                EventSpecifications.search("bengaluru", null, null, null), PageRequest.of(0, 20));
        assertThat(byCity.getContent()).extracting(Event::getTitle).containsExactly("Monsoon Express");

        var byCategory = eventRepository.findAll(
                EventSpecifications.search(null, EventCategory.SPORTS, null, null), PageRequest.of(0, 20));
        assertThat(byCategory.getContent()).extracting(Event::getTitle).contains("Derby Night");
        assertThat(byCategory.getContent()).extracting(Event::getTitle).doesNotContain("Monsoon Express");

        var byDate = eventRepository.findAll(
                EventSpecifications.search(null, null, showTime.toLocalDate(), null), PageRequest.of(0, 20));
        assertThat(byDate.getContent()).extracting(Event::getTitle).contains("Monsoon Express", "Derby Night");

        var byQuery = eventRepository.findAll(
                EventSpecifications.search(null, null, null, "monsoon"), PageRequest.of(0, 20));
        assertThat(byQuery.getContent()).extracting(Event::getTitle).containsExactly("Monsoon Express");
    }

    private Event saveEvent(String title, EventCategory category) {
        return eventRepository.save(new Event(title, "A description", category, "English", 120, "U", null, null));
    }

    private Screen screenIn(String city) {
        Venue venue = venueRepository.save(new Venue(city + " Hall", city, "Main road"));
        return screenRepository.save(new Screen(venue, "Screen 1"));
    }
}

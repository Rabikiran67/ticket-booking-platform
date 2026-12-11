package com.ticketbooking.catalog.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketbooking.catalog.show.Show;
import com.ticketbooking.catalog.show.ShowPrice;
import com.ticketbooking.catalog.show.ShowPriceRepository;
import com.ticketbooking.catalog.show.ShowRepository;
import com.ticketbooking.catalog.venue.Screen;
import com.ticketbooking.catalog.venue.SeatType;
import com.ticketbooking.catalog.venue.ScreenRepository;
import com.ticketbooking.catalog.venue.Venue;
import com.ticketbooking.catalog.venue.VenueRepository;
import java.math.BigDecimal;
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

    @Autowired
    private ShowPriceRepository showPriceRepository;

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

    @Test
    void filtersByLanguagePriceAndDateRange() {
        Event hindi = saveEvent("Night Bus", EventCategory.MOVIE, "Hindi");
        Event english = saveEvent("Quiet Room", EventCategory.MOVIE, "English");
        Screen hall = screenIn("Bengaluru");
        OffsetDateTime soon = LocalDate.now(ZoneOffset.UTC).plusDays(1).atTime(20, 0).atOffset(ZoneOffset.UTC);
        OffsetDateTime later = soon.plusDays(5);
        Show cheap = showRepository.save(new Show(hindi, hall, soon, soon.plusHours(2)));
        Show dear = showRepository.save(new Show(english, hall, later, later.plusHours(2)));
        showPriceRepository.save(new ShowPrice(cheap, SeatType.REGULAR, new BigDecimal("250.00")));
        showPriceRepository.save(new ShowPrice(dear, SeatType.REGULAR, new BigDecimal("900.00")));

        var byLanguage = eventRepository.findAll(
                EventSpecifications.search(new EventSearch(null, null, null, null, null, null, "hindi", null, java.util.List.of())),
                PageRequest.of(0, 20));
        assertThat(byLanguage.getContent()).extracting(Event::getTitle).containsExactly("Night Bus");

        var byPrice = eventRepository.findAll(
                EventSpecifications.search(new EventSearch(null, null, null, null, null, new BigDecimal("500"), null, null, java.util.List.of())),
                PageRequest.of(0, 20));
        assertThat(byPrice.getContent()).extracting(Event::getTitle).containsExactly("Night Bus");

        LocalDate from = soon.toLocalDate();
        LocalDate to = from.plusDays(2);
        var byRange = eventRepository.findAll(
                EventSpecifications.search(new EventSearch(null, null, null, from, to, null, null, null, java.util.List.of())),
                PageRequest.of(0, 20));
        assertThat(byRange.getContent()).extracting(Event::getTitle).containsExactly("Night Bus");
    }

    private Event saveEvent(String title, EventCategory category) {
        return saveEvent(title, category, "English");
    }

    private Event saveEvent(String title, EventCategory category, String language) {
        return eventRepository.save(new Event(title, "A description", category, language, 120, "U", null, null));
    }

    private Screen screenIn(String city) {
        Venue venue = venueRepository.save(new Venue(city + " Hall", city, "Main road"));
        return screenRepository.save(new Screen(venue, "Screen 1"));
    }
}

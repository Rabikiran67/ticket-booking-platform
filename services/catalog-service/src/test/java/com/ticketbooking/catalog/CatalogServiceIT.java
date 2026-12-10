package com.ticketbooking.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.redis.testcontainers.RedisContainer;
import com.ticketbooking.catalog.event.Event;
import com.ticketbooking.catalog.event.EventCategory;
import com.ticketbooking.catalog.event.EventRepository;
import com.ticketbooking.catalog.show.Show;
import com.ticketbooking.catalog.show.ShowPrice;
import com.ticketbooking.catalog.show.ShowPriceRepository;
import com.ticketbooking.catalog.show.ShowRepository;
import com.ticketbooking.catalog.venue.Screen;
import com.ticketbooking.catalog.venue.ScreenRepository;
import com.ticketbooking.catalog.venue.Seat;
import com.ticketbooking.catalog.venue.SeatRepository;
import com.ticketbooking.catalog.venue.SeatType;
import com.ticketbooking.catalog.venue.Venue;
import com.ticketbooking.catalog.venue.VenueRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class CatalogServiceIT {

    private static final String SECRET = "test-only-secret-must-be-32-bytes-min";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Container
    @ServiceConnection
    static final RedisContainer redis = new RedisContainer("redis:8.12.2");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private ScreenRepository screenRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private ShowRepository showRepository;

    @Autowired
    private ShowPriceRepository showPriceRepository;

    @MockitoSpyBean
    private EventRepository eventRepository;

    @Test
    void browseReturnsTheCatalogShapeAndUnknownIdsAreNotFound() throws Exception {
        Screen screen = screen("Browse Hall", "Bengaluru");
        Event event = eventRepository.save(new Event(
                "Browse Movie", "A film", EventCategory.MOVIE, "Hindi", 120, "U", null, null));
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1);
        Show show = showRepository.save(new Show(event, screen, start, start.plusHours(2)));
        showPriceRepository.save(new ShowPrice(show, SeatType.REGULAR, new BigDecimal("180.00")));

        mockMvc.perform(get("/api/v1/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cities", hasItem("Bengaluru")));

        mockMvc.perform(get("/api/v1/events").param("city", "Bengaluru").param("q", "browse"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Browse Movie"))
                .andExpect(jsonPath("$.page").value(0));

        mockMvc.perform(get("/api/v1/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Browse Movie"))
                .andExpect(jsonPath("$.description").value("A film"));

        mockMvc.perform(get("/api/v1/events/{id}/shows", event.getId()).param("city", "Bengaluru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.venues[0].city").value("Bengaluru"))
                .andExpect(jsonPath("$.venues[0].shows[0].id").value(show.getId().toString()));

        mockMvc.perform(get("/api/v1/shows/{id}", show.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.event.title").value("Browse Movie"))
                .andExpect(jsonPath("$.venueName").value("Browse Hall"));

        mockMvc.perform(get("/api/v1/shows/{id}/seats", show.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].rowLabel").value("A"))
                .andExpect(jsonPath("$.rows[0].seats[0].seatType").value("REGULAR"));

        mockMvc.perform(get("/api/v1/events/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Event not found"));
    }

    @Test
    void adminEndpointsCheckTheRoleAndRejectBadShows() throws Exception {
        String body = """
                {"title":"Admin Film","description":"Made by an admin","category":"MOVIE","language":"English","durationMinutes":100,"ageRating":"U"}
                """;
        mockMvc.perform(post("/api/v1/admin/events").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid or missing token"));

        mockMvc.perform(post("/api/v1/admin/events")
                        .header("Authorization", "Bearer " + token("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/events")
                        .header("Authorization", "Bearer " + token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Admin Film"));

        Screen screen = screen("Overlap Hall", "Hyderabad");
        Event event = eventRepository.save(new Event(
                "Overlap Film", "Two shows", EventCategory.MOVIE, "English", 90, "U", null, null));
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(3).withHour(18).withMinute(0).withSecond(0).withNano(0);
        String admin = token("ADMIN");
        String showJson = showJson(event.getId(), screen.getId(), start, start.plusHours(2));
        mockMvc.perform(post("/api/v1/admin/shows")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(showJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.prices[0].seatType").value("REGULAR"))
                .andExpect(jsonPath("$.prices[0].price").value(180.00));

        String overlap = showJson(event.getId(), screen.getId(), start.plusHours(1), start.plusHours(3));
        mockMvc.perform(post("/api/v1/admin/shows")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overlap))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A scheduled show already uses this screen during that time"));

        OffsetDateTime past = OffsetDateTime.now(ZoneOffset.UTC).minusDays(1);
        mockMvc.perform(post("/api/v1/admin/shows")
                        .header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(showJson(event.getId(), screen.getId(), past, past.plusHours(2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Start time must be in the future"));
    }

    @Test
    void eventCacheHitsOnceAndAnUpdateEvictsIt() throws Exception {
        Event event = eventRepository.save(new Event(
                "Cached Film", "Before", EventCategory.MOVIE, "English", 100, "U", null, null));
        clearInvocations(eventRepository);

        mockMvc.perform(get("/api/v1/events/{id}", event.getId())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cached Film"));
        verify(eventRepository, times(1)).findById(event.getId());

        String update = """
                {"title":"Cached Film Renamed","description":"After","category":"MOVIE","language":"English","durationMinutes":100,"ageRating":"U"}
                """;
        mockMvc.perform(put("/api/v1/admin/events/{id}", event.getId())
                        .header("Authorization", "Bearer " + token("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cached Film Renamed"));
        verify(eventRepository, times(3)).findById(event.getId());
    }

    private Screen screen(String venueName, String city) {
        Venue venue = venueRepository.save(new Venue(venueName, city, "Address"));
        Screen screen = screenRepository.save(new Screen(venue, "Screen 1"));
        seatRepository.save(new Seat(screen, "A", 1, SeatType.REGULAR));
        return screen;
    }

    private static String showJson(UUID eventId, UUID screenId, OffsetDateTime start, OffsetDateTime end) {
        return """
                {"eventId":"%s","screenId":"%s","startTime":"%s","endTime":"%s","prices":[{"seatType":"REGULAR","price":180.00}]}
                """.formatted(eventId, screenId, start, end);
    }

    private static String token(String role) {
        SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ticket-booking/user-service")
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("email", role.toLowerCase() + "@example.com")
                .claim("roles", List.of(role))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}

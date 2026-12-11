package com.ticketbooking.catalog.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.ticketbooking.catalog.venue.SeatType;
import com.ticketbooking.catalog.venue.Venue;
import com.ticketbooking.catalog.venue.VenueRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
@TestPropertySource(properties = "app.ai.timeout=3s")
class AiSearchServiceIT {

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
    private EventRepository eventRepository;

    @Autowired
    private ShowRepository showRepository;

    @Autowired
    private ShowPriceRepository showPriceRepository;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void aParsedIntentSearchesTheCatalog() throws Exception {
        seedComedy("Open Mic");
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().model("llama3.2:3b").build());
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("""
                {"city":"Bengaluru","categories":["COMEDY"],"dateFrom":null,"dateTo":null,"maxPrice":500,"language":null,"text":null,"confidence":0.9}
                """));

        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.1.0.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"comedy in Bengaluru under 500\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("AI"))
                .andExpect(jsonPath("$.appliedFilters.city").value("Bengaluru"))
                .andExpect(jsonPath("$.appliedFilters.categories[0]").value("COMEDY"))
                .andExpect(jsonPath("$.results.content[0].title").value("Open Mic"));

        ArgumentCaptor<Prompt> sent = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(sent.capture());
        assertThat(sent.getValue().getOptions().getModel()).isEqualTo("llama3.2:3b");
    }

    @Test
    void aTimeoutFallsBackToKeywordSearch() throws Exception {
        seedComedy("Late Laughs");
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Thread.sleep(8_000);
            return reply("{\"confidence\":0.9}");
        });

        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.1.0.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Late Laughs tonight\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("FALLBACK"))
                .andExpect(jsonPath("$.warnings[0]").value("The AI search timed out, so this is a keyword search"));
    }

    @Test
    void lowConfidenceFallsBack() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("""
                {"city":"Mumbai","categories":["MOVIE"],"confidence":0.2}
                """));

        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.1.0.3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"something vague please\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("FALLBACK"));
    }

    @Test
    void aCacheHitSkipsTheModel() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("""
                {"city":"Mumbai","categories":["CONCERT"],"confidence":0.95}
                """));
        String body = "{\"query\":\"concerts in Mumbai tonight please\"}";
        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.1.0.4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("AI"));
        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.1.0.4")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("AI"));

        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void theEleventhSearchInAMinuteIsRejected() throws Exception {
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("{\"confidence\":0.9}"));
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/search/ai")
                            .header("X-Forwarded-For", "10.9.9.9")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"query\":\"rate limit query " + i + "\"}"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/search/ai")
                        .header("X-Forwarded-For", "10.9.9.9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"rate limit query overflow\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.title").value("Too Many Requests"));
    }

    private void seedComedy(String title) {
        Venue venue = venueRepository.save(new Venue(title + " Hall", "Bengaluru", "Address"));
        Screen screen = screenRepository.save(new Screen(venue, "Screen 1"));
        Event event = eventRepository.save(new Event(title, "A night of jokes", EventCategory.COMEDY, "English", 90, "UA", null, null));
        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusDays(1);
        Show show = showRepository.save(new Show(event, screen, start, start.plusHours(2)));
        showPriceRepository.save(new ShowPrice(show, SeatType.REGULAR, new BigDecimal("400.00")));
    }

    private static ChatResponse reply(String json) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
    }
}

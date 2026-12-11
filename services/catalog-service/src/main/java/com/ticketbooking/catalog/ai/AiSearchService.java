package com.ticketbooking.catalog.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ticketbooking.catalog.city.CityQueryService;
import com.ticketbooking.catalog.common.PageResponse;
import com.ticketbooking.catalog.event.EventQueryService;
import com.ticketbooking.catalog.event.EventResponses.EventSummary;
import com.ticketbooking.catalog.event.EventSearch;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class AiSearchService {

    private static final Logger log = LoggerFactory.getLogger(AiSearchService.class);
    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final int PAGE_SIZE = 20;

    private final ObjectProvider<ChatModel> chatModels;
    private final SearchIntentValidator validator;
    private final CityQueryService cities;
    private final EventQueryService events;
    private static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final StringRedisTemplate redis;
    private final AiProperties properties;
    private final AiRateLimiter rateLimiter;
    private final MeterRegistry meterRegistry;
    private final ExecutorService executor;

    public AiSearchService(
            ObjectProvider<ChatModel> chatModels,
            SearchIntentValidator validator,
            CityQueryService cities,
            EventQueryService events,
            StringRedisTemplate redis,
            AiProperties properties,
            AiRateLimiter rateLimiter,
            MeterRegistry meterRegistry,
            ExecutorService aiSearchExecutor) {
        this.chatModels = chatModels;
        this.validator = validator;
        this.cities = cities;
        this.events = events;
        this.redis = redis;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.meterRegistry = meterRegistry;
        this.executor = aiSearchExecutor;
    }

    public AiSearchResponse search(String query, String rateKey) {
        rateLimiter.acquire(rateKey);
        Timer.Sample sample = Timer.start(meterRegistry);
        String fallbackReason = null;
        boolean cacheHit = false;
        try {
            LocalDate today = LocalDate.now(KOLKATA);
            String cacheKey = cacheKey(query, today);
            SearchIntent cached = readCache(cacheKey);
            SearchIntent raw;
            if (cached != null) {
                cacheHit = true;
                meterRegistry.counter("ai.search.cache.hits").increment();
                raw = cached;
            } else {
                raw = askModel(query, today);
                writeCache(cacheKey, raw);
            }
            if (raw.confidence() < properties.minConfidence()) {
                fallbackReason = "LOW_CONFIDENCE";
                return keyword(query, "The AI was not confident, so this is a keyword search");
            }
            ValidatedSearch cleaned = validator.clean(raw, cities.list().cities(), today);
            PageResponse<EventSummary> results = events.search(cleaned.filters(), PageRequest.of(0, PAGE_SIZE));
            return new AiSearchResponse(cleaned.intent(), applied(cleaned), cleaned.warnings(), results, "AI");
        } catch (TimeoutException ex) {
            fallbackReason = "TIMEOUT";
            return keyword(query, "The AI search timed out, so this is a keyword search");
        } catch (RateLimitedException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            fallbackReason = "ERROR";
            log.warn("ai search failed length={} reason={}", query.length(), ex.getClass().getSimpleName());
            return keyword(query, "The AI search is unavailable, so this is a keyword search");
        } finally {
            sample.stop(Timer.builder("ai.search.latency").register(meterRegistry));
            log.info(
                    "ai search length={} cache={} fallback={}",
                    query.length(),
                    cacheHit ? "hit" : "miss",
                    fallbackReason == null ? "none" : fallbackReason);
            if (fallbackReason != null) {
                meterRegistry.counter("ai.search.fallbacks").increment();
            }
        }
    }

    private SearchIntent askModel(String query, LocalDate today) throws TimeoutException {
        ChatModel model = chatModels.getIfAvailable();
        if (model == null) {
            throw new IllegalStateException("no chat model");
        }
        List<String> cityNames = cities.list().cities();
        Future<SearchIntent> future = executor.submit(() -> callModel(model, query, today, cityNames));
        try {
            return future.get(properties.timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(cause);
        }
    }

    private SearchIntent callModel(ChatModel model, String query, LocalDate today, List<String> cityNames) {
        AtomicReference<ChatResponse> captured = new AtomicReference<>();
        ChatModel capturing = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                ChatResponse response = model.call(prompt);
                captured.set(response);
                return response;
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                return model.stream(prompt);
            }

            @Override
            public ChatOptions getOptions() {
                ChatOptions options = model.getOptions();
                return options != null ? options : ChatOptions.builder().build();
            }
        };
        SearchIntent intent = ChatClient.builder(capturing)
                .build()
                .prompt()
                .system(AiPrompt.system(today, cityNames))
                .user(query)
                .call()
                .entity(SearchIntent.class, spec -> spec.useProviderStructuredOutput());
        if (intent == null) {
            throw new IllegalStateException("empty model output");
        }
        logUsage(captured.get());
        return intent;
    }

    private void logUsage(ChatResponse response) {
        if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null) {
            return;
        }
        Usage usage = response.getMetadata().getUsage();
        log.info("ai search tokens prompt={} completion={}", usage.getPromptTokens(), usage.getCompletionTokens());
    }

    private AiSearchResponse keyword(String query, String warning) {
        String text = query.trim();
        PageResponse<EventSummary> results = events.search(EventSearch.of(null, null, null, text), PageRequest.of(0, PAGE_SIZE));
        SearchIntent intent = new SearchIntent(null, List.of(), null, null, null, null, text, 0);
        AppliedFilters applied = new AppliedFilters(null, List.of(), null, null, null, null, text);
        return new AiSearchResponse(intent, applied, List.of(warning), results, "FALLBACK");
    }

    private AppliedFilters applied(ValidatedSearch cleaned) {
        SearchIntent intent = cleaned.intent();
        return new AppliedFilters(
                intent.city(),
                intent.categories(),
                intent.dateFrom(),
                intent.dateTo(),
                intent.maxPrice(),
                intent.language(),
                intent.text());
    }

    private SearchIntent readCache(String key) {
        String json = redis.opsForValue().get(key);
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSON.readValue(json, SearchIntent.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private void writeCache(String key, SearchIntent intent) {
        try {
            redis.opsForValue().set(key, JSON.writeValueAsString(intent), properties.cacheTtl());
        } catch (JsonProcessingException ex) {
            log.warn("ai search cache write failed");
        }
    }

    private String cacheKey(String query, LocalDate today) {
        String material = query.trim().toLowerCase(Locale.ROOT) + "|" + today;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
            return "ai:intent:" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}

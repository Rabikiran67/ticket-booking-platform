package com.ticketbooking.catalog.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/**
 * Runs the 25 saved sentences against the local model. Excluded from the normal build.
 * Run with: ./mvnw -pl services/catalog-service verify -Dgroups=ai-eval
 */
@Tag("ai-eval")
class AiSearchGoldenSetTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final List<String> CITIES = List.of("Bengaluru", "Hyderabad", "Mumbai");

    @Test
    void printsAccuracyPerField() throws Exception {
        LocalDate today = LocalDate.now(KOLKATA);
        String modelName = System.getenv().getOrDefault("AI_MODEL", "llama3.2:3b");
        String baseUrl = System.getenv().getOrDefault("OLLAMA_BASE_URL", "http://localhost:11434");
        OllamaChatOptions.Builder options = OllamaChatOptions.builder();
        options.model(modelName);
        OllamaChatModel model = OllamaChatModel.builder()
                .ollamaApi(OllamaApi.builder().baseUrl(baseUrl).build())
                .options(options.build())
                .build();
        ChatClient client = ChatClient.builder(model).build();
        SearchIntentValidator validator = new SearchIntentValidator();
        ObjectMapper mapper = new ObjectMapper();
        JsonNode cases = mapper.readTree(getClass().getResourceAsStream("/ai/golden-queries.json"));

        int cityHits = 0;
        int cityTotal = 0;
        int categoryHits = 0;
        int categoryTotal = 0;
        int fromHits = 0;
        int fromTotal = 0;
        int toHits = 0;
        int toTotal = 0;
        int priceHits = 0;
        int priceTotal = 0;
        int languageHits = 0;
        int languageTotal = 0;

        for (JsonNode item : cases) {
            String query = item.get("query").asText();
            SearchIntent raw = client.prompt()
                    .system(AiPrompt.system(today, CITIES))
                    .user(query)
                    .call()
                    .entity(SearchIntent.class, spec -> spec.useProviderStructuredOutput());
            ValidatedSearch cleaned = validator.clean(raw == null ? new SearchIntent(null, List.of(), null, null, null, null, null, 0) : raw, CITIES, today);
            SearchIntent intent = cleaned.intent();

            if (item.has("city") || item.has("categories")) {
                cityTotal++;
                if (same(intent.city(), text(item, "city"))) {
                    cityHits++;
                }
            }
            categoryTotal++;
            if (sameCategories(intent.categories(), item)) {
                categoryHits++;
            }
            if (item.has("dateFrom")) {
                fromTotal++;
                if (intent.dateFrom() != null && intent.dateFrom().equals(resolve(item.get("dateFrom").asText(), today))) {
                    fromHits++;
                }
            }
            if (item.has("dateTo")) {
                toTotal++;
                if (intent.dateTo() != null && intent.dateTo().equals(resolve(item.get("dateTo").asText(), today))) {
                    toHits++;
                }
            }
            if (item.has("maxPrice")) {
                priceTotal++;
                if (intent.maxPrice() != null && intent.maxPrice().compareTo(new BigDecimal(item.get("maxPrice").asText())) == 0) {
                    priceHits++;
                }
            }
            if (item.has("language")) {
                languageTotal++;
                if (intent.language() != null && intent.language().equalsIgnoreCase(item.get("language").asText())) {
                    languageHits++;
                }
            }
        }

        List<String> rows = new ArrayList<>();
        rows.add(row("city", cityHits, cityTotal));
        rows.add(row("categories", categoryHits, categoryTotal));
        rows.add(row("dateFrom", fromHits, fromTotal));
        rows.add(row("dateTo", toHits, toTotal));
        rows.add(row("maxPrice", priceHits, priceTotal));
        rows.add(row("language", languageHits, languageTotal));
        System.out.println("AI search golden set (" + cases.size() + " queries, model " + modelName + ")");
        rows.forEach(System.out::println);
    }

    private static String row(String field, int hits, int total) {
        int percent = total == 0 ? 0 : (hits * 100) / total;
        return field + " " + hits + "/" + total + " " + percent + "%";
    }

    private static boolean same(String actual, String expected) {
        if (expected == null || expected.isBlank()) {
            return actual == null || actual.isBlank();
        }
        return expected.equalsIgnoreCase(actual);
    }

    private static String text(JsonNode item, String field) {
        return item.has(field) && !item.get(field).isNull() ? item.get(field).asText() : null;
    }

    private static boolean sameCategories(List<String> actual, JsonNode item) {
        List<String> expected = new ArrayList<>();
        if (item.has("categories")) {
            item.get("categories").forEach(node -> expected.add(node.asText().toUpperCase(Locale.ROOT)));
        }
        List<String> got = actual.stream().map(value -> value.toUpperCase(Locale.ROOT)).sorted().toList();
        expected.sort(String::compareTo);
        return got.equals(expected);
    }

    private static LocalDate resolve(String token, LocalDate today) {
        return switch (token) {
            case "today" -> today;
            case "tomorrow" -> today.plusDays(1);
            case "weekend-start" -> weekendStart(today);
            case "weekend-end" -> weekendStart(today).plusDays(today.getDayOfWeek() == DayOfWeek.SUNDAY ? 0 : 1);
            case "next-friday" -> nextFriday(today);
            default -> LocalDate.parse(token);
        };
    }

    private static LocalDate weekendStart(LocalDate today) {
        int untilSaturday = (DayOfWeek.SATURDAY.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
        if (today.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return today;
        }
        return today.plusDays(untilSaturday);
    }

    private static LocalDate nextFriday(LocalDate today) {
        int until = (DayOfWeek.FRIDAY.getValue() - today.getDayOfWeek().getValue() + 7) % 7;
        return today.plusDays(until == 0 ? 7 : until);
    }
}

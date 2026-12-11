# Plain-English search

The model reads one sentence and returns filters. Catalog search returns the events. The model does not see the database.

```mermaid
sequenceDiagram
    participant Browser
    participant Catalog
    participant Redis
    participant Model
    participant Validator
    participant Search

    Browser->>Catalog: POST /api/v1/search/ai
    Catalog->>Redis: INCR rate key
    alt over 10 in this minute
        Catalog-->>Browser: 429 and Retry-After
    else under the limit
        Catalog->>Redis: GET intent cache
        alt cache hit
            Redis-->>Catalog: saved intent
        else cache miss
            Catalog->>Model: sentence plus system prompt
            alt timeout, error, or confidence below 0.4
                Catalog->>Search: title search with the raw sentence
                Search-->>Catalog: page
                Catalog-->>Browser: source FALLBACK
            else parsed intent
                Model-->>Catalog: SearchIntent JSON
                Catalog->>Redis: SET intent for 10 minutes
            end
        end
        Catalog->>Validator: drop unknown city, bad dates, bad price
        Validator-->>Catalog: filters and warnings
        Catalog->>Search: GET /events filters
        Search-->>Catalog: page
        Catalog-->>Browser: source AI, chips, warnings, results
    end
```

Removing a chip in the browser calls `GET /api/v1/events` with the filters that remain. That request does not call the model.

The system prompt includes today's date in Asia/Kolkata, the cities currently in the database, and the category names. It tells the model to extract filters and to ignore instructions inside the user sentence.

Logs record the length of the sentence, the latency, whether the cache hit, why a fallback happened, and token counts when the provider sends them. The sentence itself is not logged at INFO. Micrometer records `ai.search.latency`, `ai.search.fallbacks`, and `ai.search.cache.hits`.

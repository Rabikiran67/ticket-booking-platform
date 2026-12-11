# catalog-service API

Base URL when the service runs locally: `http://localhost:8082`.

Successful JSON uses `application/json`. Errors use `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `ProblemDetail`). A validation error adds an `errors` array of `{field, message}`.

Browse endpoints are public. Admin endpoints need `Authorization: Bearer <accessToken>` where the token's `roles` claim contains `ADMIN`. The token is issued by `user-service` (port 8081). Catalog checks the signature and the issuer. It does not call user-service.

Start catalog with the `local` profile so Flyway loads the seed (three cities, venues, screens, seats, six events, shows for the next seven days). The seed event "The Last Screening" has id `aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1` and plays in Bengaluru.

Paged lists use this shape, not Spring's `Page` object:

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
```

`Page` changes shape between Spring versions and leaks `pageable` internals. A record we own stays stable. The other option is `@EnableSpringDataWebSupport(pageSerializationMode = VIA_DTO)`, which tells Spring to write a similar DTO. We return `PageResponse` ourselves so the fields are explicit.

## GET /api/v1/cities

Public. Distinct cities that have at least one venue. Cached for one hour.

```json
{"cities":["Bengaluru","Hyderabad","Mumbai"]}
```

```text
curl.exe -s http://localhost:8082/api/v1/cities
```

## GET /api/v1/events

Public. Paged search. Not cached.

| Query | Meaning |
| --- | --- |
| `city` | Only events that have an upcoming `SCHEDULED` show in that city. |
| `category` | `MOVIE`, `CONCERT`, `COMEDY`, `SPORTS`, or `THEATRE`. |
| `date` | `YYYY-MM-DD` in UTC. Only events with an upcoming show that starts on that day. |
| `dateFrom` / `dateTo` | UTC days. Upcoming shows whose start falls in that inclusive range. `date` still works on its own. |
| `maxPrice` | Events with an upcoming `SCHEDULED` show whose cheapest seat price is at most this amount. |
| `language` | Case-insensitive match on the event language, for example `Hindi`. |
| `q` | Case-insensitive match on the title. |
| `page` | Zero-based. Default 0. |
| `size` | Default 20. Maximum 100. |

If `city`, `date`, `dateFrom`, `dateTo`, or `maxPrice` is set, an event with no matching upcoming show is left out. Language and `q` filter the event row itself. If none of the show filters are set, events are listed even when they have no shows.

Each item is `{id, title, category, language, durationMinutes, posterUrl}`. Age rating and description are on the event details endpoint.

```text
curl.exe -s "http://localhost:8082/api/v1/events?city=Bengaluru&q=screening&page=0&size=20"
```

## POST /api/v1/search/ai

Public. Body `{ "query": "..." }` from 3 to 200 characters. The model turns the sentence into filters. The normal event search returns the page. The model does not invent events.

```json
{"intent":{"city":"Bengaluru","categories":["COMEDY"],"dateFrom":"2026-12-13","dateTo":"2026-12-14","maxPrice":500,"language":null,"text":null,"confidence":0.9},"appliedFilters":{"city":"Bengaluru","categories":["COMEDY"],"dateFrom":"2026-12-13","dateTo":"2026-12-14","maxPrice":500,"language":null,"text":null},"warnings":[],"results":{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0},"source":"AI"}
```

`source` is `AI` or `FALLBACK`. Fallback means the model timed out, failed, or returned confidence below 0.4, and `results` is a title search for the raw sentence. More than 10 calls in a minute from one IP (or one user id) is 429 with a `Retry-After` header.

```text
curl.exe -s -X POST http://localhost:8082/api/v1/search/ai -H "Content-Type: application/json" --data-binary "@query.json"
```

## GET /api/v1/events/{id}

Public. One event. Cached for 10 minutes. Unknown id is 404 `Event not found`.

```json
{"id":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1","title":"The Last Screening","description":"A projectionist stays for one more show.","category":"MOVIE","language":"English","durationMinutes":148,"ageRating":"UA","releaseDate":"2026-11-20","posterUrl":"https://example.com/posters/last-screening.jpg","createdAt":"2026-12-10T10:59:40.626595Z","updatedAt":"2026-12-10T10:59:40.626595Z"}
```

```text
curl.exe -s http://localhost:8082/api/v1/events/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1
```

## GET /api/v1/events/{id}/shows

Public. Upcoming scheduled shows for that event, grouped by venue. Optional `city` and `date` (UTC day). Not cached, because the grouping depends on those filters and on "now".

```json
{"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1","venues":[{"venueId":"11111111-1111-1111-1111-111111111111","venueName":"PVR Forum Mall","city":"Bengaluru","shows":[{"id":"...","startTime":"...","endTime":"...","screenName":"Screen 1","status":"SCHEDULED"}]}]}
```

```text
curl.exe -s "http://localhost:8082/api/v1/events/aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1/shows?city=Bengaluru"
```

## GET /api/v1/shows/{id}

Public. The show plus its event summary, venue, screen, and prices. Cached for 10 minutes. Unknown id is 404 `Show not found`.

```json
{"id":"...","startTime":"...","endTime":"...","status":"SCHEDULED","event":{"id":"...","title":"The Last Screening","category":"MOVIE","language":"English","durationMinutes":148,"posterUrl":"https://example.com/posters/last-screening.jpg"},"venueId":"...","venueName":"PVR Forum Mall","city":"Bengaluru","screenName":"Screen 1","prices":[{"seatType":"REGULAR","price":200.00},{"seatType":"PREMIUM","price":350.00},{"seatType":"RECLINER","price":500.00}]}
```

```text
curl.exe -s http://localhost:8082/api/v1/shows/<show-id>
```

## GET /api/v1/shows/{id}/seats

Public. The seat layout and the price for each seat's type. This is not availability. `booking-service` will say which seats are free. Cached for one hour.

```json
{"showId":"...","screenName":"Screen 1","rows":[{"rowLabel":"A","seats":[{"id":"...","seatNumber":1,"seatType":"REGULAR","price":200.00}]}]}
```

Rows A–B are `REGULAR`, C–F are `PREMIUM`, G–H are `RECLINER` in the local seed. Twelve seats per row.

```text
curl.exe -s http://localhost:8082/api/v1/shows/<show-id>/seats
```

## POST /api/v1/admin/events

Admin. 201 and the event details. 401 with no token. 403 with a `USER` token.

```json
{"title":"Night Drive","description":"A new film","category":"MOVIE","language":"Hindi","durationMinutes":120,"ageRating":"UA","releaseDate":"2026-12-20","posterUrl":null}
```

```text
curl.exe -s -X POST http://localhost:8082/api/v1/admin/events -H "Authorization: Bearer <admin-token>" -H "Content-Type: application/json" -d "{\"title\":\"Night Drive\",\"description\":\"A new film\",\"category\":\"MOVIE\",\"language\":\"Hindi\",\"durationMinutes\":120,\"ageRating\":\"UA\"}"
```

PowerShell removes quotes inside a curl string. Write the JSON to a file and send it with `--data-binary "@file.json"` when the body is rejected as invalid JSON.

## PUT /api/v1/admin/events/{id}

Admin. Same body as create. 200 and the updated event. Evicts the event cache and the show caches for that event.

## DELETE /api/v1/admin/events/{id}

Admin. 204 when the event has no shows. 409 when shows still point at it.

## POST /api/v1/admin/venues

Admin. Creates a venue, its screens, and the seat rows. Row letters start at A. A row listed in both `premiumRows` and `reclinerRows` is 400. Rows not listed are `REGULAR`. Evicts the cities cache.

```json
{"name":"PVR New","city":"Bengaluru","address":"MG Road","screens":[{"name":"Screen 1","rows":8,"seatsPerRow":12,"premiumRows":["C","D","E","F"],"reclinerRows":["G","H"]}]}
```

201 body: `{id, name, city, address, screens:[{id, name, seatCount}]}`.

## POST /api/v1/admin/shows

Admin. One price is required for every seat type that exists on the screen. 201 and the show details.

| Status | When |
| --- | --- |
| 400 | `startTime` is not in the future, `endTime` is not after `startTime`, or a seat type on the screen has no price. |
| 409 | Another `SCHEDULED` show on that screen overlaps this window. Touching endpoints (one ends when the next starts) are allowed. |
| 404 | Unknown event or screen. |

```json
{"eventId":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1","screenId":"<screen-2-id>","startTime":"2026-12-18T14:00:00Z","endTime":"2026-12-18T17:00:00Z","prices":[{"seatType":"REGULAR","price":200.00},{"seatType":"PREMIUM","price":350.00},{"seatType":"RECLINER","price":500.00}]}
```

The seed already books Screen 1 in each venue from 18:00 to 21:00 UTC for the next seven days. A new show in that window on Screen 1 returns 409. Use Screen 2, or a time outside 18:00–21:00.

## PATCH /api/v1/admin/shows/{id}/cancel

Admin. Sets status to `CANCELLED`. 200 and the show. Evicts the show cache and the seat-layout cache. A cancelled show no longer blocks the screen.

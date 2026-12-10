# ADR 0009: Synchronous HTTP from booking-service to catalog-service

## Status

Accepted

## Date

2026-12-10

## Context

A hold has to know that the show exists, is `SCHEDULED`, and has not started, and it has to know which seats belong to that show and what they cost. That data lives in `catalog-service`. Booking must not read `catalog_db`. Each service owns its database.

The call happens on the request path. The customer is waiting. Catalog can be down, slow, or restarted.

## Decision

`booking-service` calls catalog with a Spring HTTP interface (`@HttpExchange`) backed by `RestClient`.

- Base URL is `CATALOG_BASE_URL`, default `http://localhost:8082`.
- Connect timeout is 2 seconds. Read timeout is 3 seconds. A hung catalog returns 503 `Catalog is unavailable` instead of holding the booking thread until the client gives up on its own.
- HTTP 404 from catalog becomes 404 `Show not found`. Any other HTTP error, a timeout, or a connection failure becomes 503.
- The client is synchronous. The booking thread waits for the response, then continues with the hold or the confirm.

We accept this dependency for now. The show and the price are facts booking cannot invent, and a wrong price or a seat from another screen is worse than a short wait. There is one catalog instance on this laptop. A cache of show facts, a retry, and a circuit breaker are the next hardening, not this step.

## Consequences

- Catalog latency is added to every hold, confirm, cancel, and availability call. Timeouts cap that wait at about 5 seconds.
- A catalog outage fails those calls with 503. Holds already stored in Redis stay until they expire. Confirmed bookings stay in `booking_db`. We do not guess a price while catalog is down.
- The interface is a Java method, so the call looks like a local call. It is still a network call. Timeouts and the 503 mapping exist because of that.
- Later we can cache the seat layout (it changes only when an admin edits the screen) and the show status (short TTL, because cancel and start time matter). That cache must not answer "is this seat free?". Availability stays a live read of Redis and `booking_db`.

## Alternatives considered

- Async HTTP (another thread, `CompletableFuture`, or a reactive client). The customer still waits for the hold response. Async would free the servlet thread during the catalog call, which matters when many calls are in flight, and it complicates the transaction boundary on confirm. One synchronous call with a short timeout is the right size until the load test says the threads are the bottleneck. Rejected for this step.
- Copy the show and the seats into `booking_db` when the show is published. That removes the runtime dependency and is a real option once catalog emits events. We do not have Kafka in this step, and a copied price can go stale. Rejected until events exist.
- Read `catalog_db` from booking. Breaks the database-per-service rule. Rejected.

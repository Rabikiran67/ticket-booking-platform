# ADR 0016: Live seat updates over WebSocket and STOMP

## Status

Accepted

## Context

People watching the same show need to see a seat turn held or booked without refreshing. The update is one-way: the server tells the browser. The browser does not send seat commands on that socket. Holds and bookings stay on HTTP.

More than one booking-service process can run. A browser connected to instance A must see a hold created on instance B.

## Decision

booking-service exposes a STOMP endpoint at `/ws`. Browsers subscribe to `/topic/shows/{showId}/seats`. They cannot send messages. The allowed browser origin is configured (`http://localhost:5173` locally).

A message is `{ showId, changes: [{ seatId, status }], occurredAt }`. Status is `AVAILABLE`, `HELD`, or `BOOKED`.

The service publishes the message only after the database transaction commits (`@TransactionalEventListener(phase = AFTER_COMMIT)`). A hold has no database transaction, so the same listener runs immediately after the Redis script succeeds.

Every message is published on the Redis channel `seat-updates`. Each instance subscribes and forwards the message to the WebSocket clients connected to that instance. The in-memory STOMP broker only knows its own browsers, so it cannot do this fan-out by itself.

Redis is started with `notify-keyspace-events Ex`. When a `hold:<showId>:<seatId>` key expires, the service publishes `AVAILABLE`. `holdinfo:` keys are ignored. These notifications are best effort: Redis can drop them, and a delayed notice can arrive after someone else has taken the seat. The browser therefore treats a live message as a hint and re-reads `GET /api/v1/shows/{id}/availability` on reconnect and every 60 seconds while the page is visible.

Server-Sent Events would also work. The stream is one-way, which is what SSE is for. STOMP was chosen because the topic name, subscribe, and reconnect client are a small standard, and a later feature can add a second topic without a new endpoint. Polling alone would work and is the fallback already built into the page. It is not enough on its own when many people are watching one show, because every browser would ask on its own timer.

## Consequences

- A message sent before commit can tell a browser a seat is booked, then the transaction rolls back. The seat looks taken until the next refetch. Publishing after commit avoids that.
- Live messages can be missed. The availability endpoint remains the source of truth.
- The Vite dev server proxies `/ws` with WebSocket support. Deployment will put the same path on the gateway.

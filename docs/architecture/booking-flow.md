# Booking flow

`booking-service` holds seats in Redis for 10 minutes. Confirm inserts `PENDING_PAYMENT` and asks `payment-service` to take the money. The payment sequence, including a late success that refunds, is in [payment-flow](payment-flow.md).

Catalog owns the show, the seats, and the prices. Booking asks catalog over HTTP ([ADR 0009](../adr/0009-sync-http-from-booking-to-catalog.md)). Booking never reads `catalog_db`.

## Pick, hold, confirm, expire

```mermaid
sequenceDiagram
  actor Customer
  participant Book as booking-service
  participant Cat as catalog-service
  participant Redis as Redis
  participant DB as booking_db

  Customer->>Book: GET /shows/{id}/availability
  Book->>Cat: Show and seat layout
  Book->>Redis: MGET hold keys
  Book->>DB: Active booking_seats
  Book-->>Customer: AVAILABLE, HELD, or BOOKED

  Customer->>Book: POST /shows/{id}/holds
  Book->>Cat: Show must be SCHEDULED and in the future
  Book->>DB: Reject seats that are already booked
  Book->>Redis: Lua acquire (all seats or none)
  Book-->>Customer: 201 holdId, or 409 taken seats

  alt Customer confirms in time
    Customer->>Book: POST /bookings (Idempotency-Key)
    Book->>Redis: Hold still exists and belongs to this user
    Book->>DB: Insert PENDING_PAYMENT and seats
    Book->>Redis: Lua release, only if the value is still this hold
    Book-->>Customer: 201 PENDING_PAYMENT and a checkout URL
  else Hold expires or is released
    Redis-->>Redis: TTL deletes the keys
    Customer->>Book: POST /bookings
    Book-->>Customer: 410 Hold expired or not found
  end
```

Availability is public. Hold, confirm, and cancel need the JWT. The user id is the token `sub`.

A second customer who holds a taken seat gets 409 and a `takenSeatIds` list. The script does not hold the seats that were free in that request. It is all or nothing.

## Booking status

```mermaid
stateDiagram-v2
  [*] --> HELD: seats held in Redis
  HELD --> PENDING_PAYMENT: confirm before the hold TTL
  HELD --> [*]: TTL or DELETE /holds/{id}
  PENDING_PAYMENT --> CONFIRMED: payment succeeded
  PENDING_PAYMENT --> CANCELLED: payment failed, or payment-service was down
  PENDING_PAYMENT --> EXPIRED: payment window ended
  CONFIRMED --> CANCELLED: owner cancels before the show starts
```

Stored statuses are `PENDING_PAYMENT`, `CONFIRMED`, `CANCELLED`, and `EXPIRED`. A `PENDING_PAYMENT` seat shows as `HELD`. A `CONFIRMED` seat shows as `BOOKED`.

Cancel sets `released_at` on the seat rows. Those rows leave the partial unique index, and availability shows `AVAILABLE` again. Cancelling a `CONFIRMED` booking also requests a refund. A cancel after the show has started is 400. A concurrent cancel that loses the `@Version` check is 409. Past `expires_at`, a job sets `EXPIRED` with `FOR UPDATE SKIP LOCKED` so two instances do not take the same row. That job is described in [payment-flow](payment-flow.md).

## Browser journey

The seat map at `/shows/{id}` is public. Hold, checkout, and the ticket need a login. The path is:

1. The page loads the catalog show and seat layout, then availability.
2. The customer selects up to 10 seats and posts a hold. The checkout page counts down to `expiresAt`.
3. Pay posts the booking with one `Idempotency-Key` kept for that hold. A retry uses the same key.
4. The mock gateway page calls `/mock-gateway/orders/{id}/pay`. The status page polls the booking until it is `CONFIRMED`, `CANCELLED`, or `EXPIRED`.
5. The ticket image is fetched with the bearer token and shown from a blob URL. An `<img src>` cannot send that header.

## Live updates

A hold, a release, a confirmation, a failure, a cancel, an expiry, and a Redis hold-key timeout all publish one seat message. The publish waits until the database transaction commits. The message goes to Redis, and every booking-service instance forwards it to its own browsers.

```mermaid
flowchart LR
  A["booking-service A"] --> R["Redis channel seat-updates"]
  B["booking-service B"] --> R
  R --> A
  R --> B
  A --> S1["STOMP /topic/shows/{id}/seats"]
  B --> S2["STOMP /topic/shows/{id}/seats"]
  S1 --> C1[Browsers on A]
  S2 --> C2[Browsers on B]
```

The browser writes those changes into the TanStack Query cache. If the socket drops, it reconnects and reads availability again. A live message is a hint. Availability is the truth. See [ADR 0016](../adr/0016-live-seat-updates-websocket-stomp.md).

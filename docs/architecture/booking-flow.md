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

# Booking flow

`booking-service` holds seats in Redis for 10 minutes and then writes a `CONFIRMED` booking. Payment is Step 6. Until then, confirm skips payment on purpose. The status is still `CONFIRMED` so the seat is sold, and the code marks that shortcut as temporary.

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
    Book->>DB: Insert booking and seats
    Book->>Redis: Lua release, only if the value is still this hold
    Book-->>Customer: 201 booking (200 if the same key is repeated)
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
  HELD --> CONFIRMED: confirm before expiry (temporary, no payment yet)
  HELD --> [*]: TTL or DELETE /holds/{id}
  CONFIRMED --> CANCELLED: owner cancels before the show starts
  CANCELLED --> [*]

  state future {
    [*] --> PENDING_PAYMENT: confirm will create this once payments exist
    PENDING_PAYMENT --> CONFIRMED: payment succeeds
    PENDING_PAYMENT --> EXPIRED: payment window ends
  }
```

`PENDING_PAYMENT` and `EXPIRED` are not in the database check constraint yet. The diagram keeps them so Step 6 does not invent a new story. Today the only stored statuses are `CONFIRMED` and `CANCELLED`.

Cancel sets `released_at` on the seat rows. Those rows leave the partial unique index, and availability shows `AVAILABLE` again. A cancel after the show has started is 400. A concurrent cancel that loses the `@Version` check is 409.

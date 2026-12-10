# Architecture overview

Status: `user-service`, `catalog-service`, `booking-service`, `payment-service`, and `notification-service` are running. The API gateway on this page is still the plan. The catalog tables are drawn in [catalog-data-model](catalog-data-model.md). Holds are drawn in [booking-flow](booking-flow.md). Payment is drawn in [payment-flow](payment-flow.md). Kafka topics are drawn in [events](events.md).

How a client registers, logs in, and calls `/api/v1/users/me` is drawn in [authentication](authentication.md).

## The picture in plain English

SeatSync is a set of small backend services behind one API gateway. The React application will talk to the gateway. The gateway will route each request to the service that owns that part of the product.

Each service owns one job:

| Service | What it owns |
| --- | --- |
| `api-gateway` | The HTTP front door. Clients call this, and it forwards the call. |
| `user-service` | Accounts: sign up, log in, and JWTs. |
| `catalog-service` | Movies, events, venues, and shows. |
| `booking-service` | Seat holds and confirmed bookings. |
| `payment-service` | Taking payment for a booking. |
| `notification-service` | Messages to the customer, including the ticket. |

Durable data lives in PostgreSQL. Users, the catalog, bookings, payments, and notifications each have their own database, so one service does not read or write another service's tables. Notification-service reacts to `booking.events`. It does not own the booking record.

Redis has two jobs. `booking-service` stores a seat hold with a 10 minute expiry. `catalog-service` uses Redis as a browse cache. The hold is the one that must stay correct under a crowd.

Kafka carries events between services. A confirmed booking is a fact other services can hear. `notification-service` listens and emails the ticket. Services do not send email by reaching into each other's code.

The QR code is signed by booking-service and drawn into that email. The live seat map (WebSockets) and plain-English search are later weeks. They sit on top of this shape. They are not separate systems with their own databases.

## System map

```mermaid
flowchart TB
  Web[React frontend]
  GW[api-gateway]

  User[user-service]
  Catalog[catalog-service]
  Booking[booking-service]
  Payment[payment-service]
  Notify[notification-service]

  UserDB[(PostgreSQL user)]
  CatalogDB[(PostgreSQL catalog)]
  BookingDB[(PostgreSQL booking)]
  PaymentDB[(PostgreSQL payment)]
  Redis[(Redis holds and cache)]
  Kafka[Kafka]

  Web --> GW
  GW --> User
  GW --> Catalog
  GW --> Booking
  GW --> Payment

  User --> UserDB
  Catalog --> CatalogDB
  Booking --> BookingDB
  Booking --> Redis
  Payment --> PaymentDB

  Booking --> Kafka
  Payment --> Kafka
  Kafka --> Notify
  Kafka --> Booking
```

The gateway box is still the plan. `notification-service` is woken by Kafka, because the customer does not call it to "send me a ticket" as a separate step. The event names are in [events](events.md).

## Booking flow

This is the path that has to stay correct under a crowd. Holds and the booking row are in [booking-flow](booking-flow.md). Payment, the webhook, and the refund when a success arrives late are in [payment-flow](payment-flow.md). The list below is the full product path. The running notify step is Kafka, not an HTTP callback. See [events](events.md).

1. The customer picks seats for a show.
2. `booking-service` writes a hold in Redis. The hold belongs to that customer and expires after 10 minutes. While the hold exists, another customer cannot take those seats.
3. Confirm writes `PENDING_PAYMENT` and releases the Redis hold. The customer pays through `payment-service`.
4. If payment succeeds before `expires_at`, the booking becomes `CONFIRMED`. The seat was already owned by the booking row. A partial unique index on the seat is the backstop if two confirms race.
5. `booking-service` publishes a "booking confirmed" event to Kafka. `notification-service` consumes it and sends the ticket.

If the hold expires before confirm, the Redis key disappears. The seats return to the pool. There is no confirmed booking, so there is nothing to send.

The sequence below is the same story, including the API gateway that is not built yet. The arrow from payment back to booking is `payment.events` on Kafka. That choice is [ADR 0012](../adr/0012-kafka-with-transactional-outbox.md).

```mermaid
sequenceDiagram
  actor Customer
  participant Web as Frontend
  participant GW as api-gateway
  participant Book as booking-service
  participant Redis as Redis
  participant Pay as payment-service
  participant DB as PostgreSQL
  participant Kafka as Kafka
  participant Note as notification-service

  Customer->>Web: Pick seats
  Web->>GW: Hold these seats
  GW->>Book: Hold these seats
  Book->>Redis: Save hold for 10 minutes
  Book-->>Customer: Seats are held

  Customer->>Web: Pay
  Web->>GW: Pay for this hold
  GW->>Pay: Take payment
  Pay-->>Book: Payment succeeded on Kafka
  Book->>DB: Save the confirmed booking
  Book->>Redis: Remove the hold
  Book->>Kafka: Booking confirmed
  Kafka->>Note: Booking confirmed
  Note-->>Customer: Send the ticket
```

## What this page does not decide

Payment provider, AI provider, Kubernetes layout, and the WebSocket message format are later decisions. Each one that is hard to reverse will be an ADR in [docs/adr](../adr/README.md).

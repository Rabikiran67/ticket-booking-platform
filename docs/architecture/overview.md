# Architecture overview

Status: `user-service` and `catalog-service` are running. The gateway, bookings, payments, and notifications on this page are still the plan. The catalog tables are drawn in [catalog-data-model](catalog-data-model.md).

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

Durable data lives in PostgreSQL. Users, the catalog, bookings, and payments each have their own database, so one service does not read or write another service's tables. The notification service is planned to react to events. It does not own the booking record.

Redis has two planned jobs. The important one is the seat hold: when a customer picks seats, `booking-service` stores that hold in Redis with a 10 minute expiry. Redis is also the cache.

Kafka carries events between services. A confirmed booking is a fact other services can hear. `notification-service` will listen and send the ticket. Services will not send email by reaching into each other's code.

The live seat map (WebSockets), the QR code on the ticket, and plain-English search are later weeks. They sit on top of this shape. They are not separate systems with their own databases.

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

The arrows are the plan. The gateway is the only HTTP door for the browser. `notification-service` is woken by Kafka, because the customer does not call it to "send me a ticket" as a separate step. The exact event names will be chosen when those services are built.

## Booking flow

This is the path that has to stay correct under a crowd.

1. The customer picks seats for a show.
2. `booking-service` writes a hold in Redis. The hold belongs to that customer and expires after 10 minutes. While the hold exists, another customer cannot take those seats.
3. The customer pays through `payment-service`.
4. If payment succeeds in time, `booking-service` writes a confirmed booking to PostgreSQL and removes the Redis hold. The seat is sold.
5. `booking-service` publishes a "booking confirmed" event to Kafka. `notification-service` consumes it and sends the ticket.

If payment never finishes, the Redis key expires at 10 minutes. The seats return to the pool. There is no confirmed booking, so there is nothing to send.

The sequence below is the same story. The arrow from payment back to booking shows the order of steps. Whether that step is an HTTP call or a Kafka event will be decided when payments are built, and that choice will get its own ADR.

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
  Pay-->>Book: Payment succeeded
  Book->>DB: Save the confirmed booking
  Book->>Redis: Remove the hold
  Book->>Kafka: Booking confirmed
  Kafka->>Note: Booking confirmed
  Note-->>Customer: Send the ticket
```

## What this page does not decide

Payment provider, AI provider, Kubernetes layout, and the WebSocket message format are later decisions. Each one that is hard to reverse will be an ADR in [docs/adr](../adr/README.md).

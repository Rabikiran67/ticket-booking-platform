# ADR 0013: Event contracts and versioning

## Status

Accepted

## Date

2026-12-10

## Context

Payment, booking, and notification do not share a database. If notification-service called booking-service to learn the venue, the screen, and the seat list, a booking outage would stop email, and notification would need a client, a timeout, and a secret for every service it reads.

The bytes on Kafka still need a shape both sides agree on. A renamed field or a missing `bookingId` is a production incident that looks like a poison message.

## Decision

`libs/event-contracts` is a plain Java module. It has no Spring dependency. The records are the contract:

- `PaymentSucceeded`, `PaymentFailed`, `RefundSucceeded`
- `BookingConfirmed`, `BookingCancelled`, `BookingExpired`

Every event has `eventId` (UUID), `eventType`, `version` (int, currently 1), and `occurredAt`. The rest of the record is the data the consumer needs. JSON is the wire format, using the Jackson that each service already has. The contracts jar does not depend on Jackson.

This is event-carried state transfer. `BookingConfirmed` includes the email address, the show title, the venue, the screen, the start time, the seats, the total, and the signed ticket token. Notification-service renders the email from the event. It does not call booking, catalog, or user-service.

`version` is how we change the shape. A consumer that sees a version it does not know treats the record as poison and sends it to the dead-letter topic. It does not guess.

The message key is the booking id, separate from the JSON body, so the partition choice does not depend on parsing the payload.

## Consequences

- Notification can send mail while booking-service is down, as long as the event is already on the topic.
- Events get larger. A confirmed booking carries the seat list. We accept that so the consumer stays free of HTTP.
- A shared jar means a producer and a consumer change in the same repository and the same release. That fits this monorepo. It is awkward the day a team wants to ship one service alone.
- JSON has no compiled schema check at the broker. A wrong field is caught when a consumer fails to parse it, which we treat as poison.

## Alternatives considered

- Notification calls the other services (request/response). The email would always see fresh data, and a cancelled booking could not be emailed from a stale event. It also makes notification unavailable whenever booking is unavailable, which is the coupling we are removing. Rejected.
- A schema registry with Avro or Protobuf. The broker (or the registry) rejects a payload that does not match the registered schema, and old and new readers can be deployed separately. That is the right next step when more than one team produces these events or when we need to evolve a field without a lockstep release. We do not need a registry to learn the pattern. Rejected for this step.
- Put only the ids on the event and let the consumer load the rest. Smaller messages, and a second source of truth to call. Rejected for the same reason as the first alternative.

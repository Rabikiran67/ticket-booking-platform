# Events

Services that must not wait on each other write a row to their own outbox and a relay publishes it to Kafka. The decision is [ADR 0012](../adr/0012-kafka-with-transactional-outbox.md). The record shapes are [ADR 0013](../adr/0013-event-contracts-and-versioning.md).

The message key is always the booking id. Kafka hashes the key to a partition. Events for one booking stay in that partition, in the order they were appended. Events for two bookings can run in parallel on different partitions. Order is not guaranteed across partitions.

## Topics

| Topic | Key | Producer | Consumers | Events |
| --- | --- | --- | --- | --- |
| `payment.events` | booking id | payment-service outbox | booking-service (`booking-service`) | `PaymentSucceeded`, `PaymentFailed`, `RefundSucceeded` |
| `payment.events.DLT` | booking id | booking-service error handler | nobody yet (inspect in Kafka UI) | the same records, after retries, plus poison payloads |
| `booking.events` | booking id | booking-service outbox | notification-service (`notification-service`) | `BookingConfirmed`, `BookingCancelled`, `BookingExpired` |
| `booking.events.DLT` | booking id | notification-service error handler | nobody yet | the same records, after retries, plus poison payloads |

Each topic has 3 partitions and replication factor 1. The apps create them with `NewTopic` beans. Creating an existing topic again is safe.

## Flow

```mermaid
sequenceDiagram
  participant Mock as Mock gateway
  participant Pay as payment-service
  participant PayDB as payment_db
  participant Kafka as Kafka
  participant Book as booking-service
  participant BookDB as booking_db
  participant Note as notification-service
  participant Mail as Mailpit

  Mock->>Pay: Signed webhook SUCCEEDED, FAILED, or refund
  Pay->>PayDB: Status change and outbox row, one transaction
  Pay->>Kafka: Relay sends payment.events, key = bookingId
  Kafka->>Book: payment.events
  Book->>BookDB: Confirm, cancel, or refund request, plus processed_events
  Book->>BookDB: Booking outbox row in that same transaction
  Book->>Kafka: Relay sends booking.events, key = bookingId
  Kafka->>Note: booking.events
  Note->>Mail: One email per event id
```

`RefundSucceeded` is recorded by booking and does not change the booking again. A `PaymentSucceeded` that arrives after the booking is `EXPIRED` or `CANCELLED` does not confirm. Booking calls payment-service over HTTP to refund. That HTTP call stays, because booking needs the refund accepted before it finishes the message.

Booking still calls catalog over HTTP when it creates or cancels a booking. It needs the show before it can answer the customer. That request/response is [ADR 0009](0009-sync-http-from-booking-to-catalog.md). The payment result is the opposite: payment does not need booking's answer in the webhook request, so it is an event.

# ADR 0010: Payment saga with a mock gateway

## Status

Accepted

## Date

2026-12-10

## Context

A seat is not sold when the customer clicks "book". It is sold when the money is taken. Between those two moments the seat has to stay unavailable to everyone else, and it has to come back if the customer never pays or the payment fails.

A payment gateway (Razorpay, Stripe) does not answer inside the booking request. The customer is sent to a checkout page. The gateway later calls our server with a webhook. The browser must not be the thing that tells us the payment succeeded. A customer can close the tab, the network can drop the response, and a forged page can claim success.

Booking and payment are different services with different databases. One database transaction cannot cover both. Two-phase commit (a coordinator that asks every database to prepare, then commit) holds locks across the network and fails in messy ways when one participant crashes. We will not use it.

## Decision

`payment-service` owns payments in `payment_db`. `booking-service` owns the booking. They cooperate as a saga: each service commits its own transaction, and a failure later is undone by a compensating action.

- `POST /api/v1/bookings` inserts the booking as `PENDING_PAYMENT` with `expires_at = now + PAYMENT_TTL` (default 10 minutes), releases the Redis hold, and calls `POST /internal/payments`. The database row, not the Redis key, now owns the seats. The partial unique index from [ADR 0008](0008-seat-holds-with-redis-lua-and-db-unique-index.md) still refuses a second active row.
- If payment-service cannot be reached, booking marks the row `CANCELLED`, releases the seats, and returns 503.
- The gateway sits behind `PaymentGateway` (`createOrder`, `requestRefund`). `MockPaymentGateway` is the default. A later `RazorpayTestGateway` can implement the same interface. The rest of the service does not change.
- The mock does not write our tables. `POST /mock-gateway/orders/{gatewayOrderId}/pay` waits 1 to 2 seconds and then POSTs a webhook. The webhook body is signed with HMAC-SHA256 in `X-Signature`, using `PAYMENT_WEBHOOK_SECRET`. A bad or missing signature is 401. `processed_webhook_events.event_id` is the primary key, so the same event is applied once.
- A `payment.succeeded` webhook moves the payment to `SUCCEEDED` and then calls `POST /internal/bookings/{bookingId}/payment-result`. `payment.failed` moves it to `FAILED`. Booking confirms, or cancels and releases the seats.
- That HTTP call uses Spring Framework 7 `@Retryable` (`org.springframework.resilience.annotation.Retryable`, turned on with `@EnableResilientMethods`) with exponential backoff. If it still fails, `booking_notified` stays false and a `@Scheduled` job tries again. Step 7 replaces this call with Kafka and a transactional outbox. An outbox row is written in the same database transaction as the payment update, so a crash cannot lose the "please tell booking" fact. HTTP can lose it in the gap between our commit and the other service's commit.
- If the webhook says succeeded but the booking is already `EXPIRED` or `CANCELLED`, booking does not confirm. It asks payment-service to refund. That refund is the compensating action.
- Amounts are stored as `amount_minor` (paise) and `currency` (`INR`). Rupees exist only at the edge, as `BigDecimal`.

## Consequences

- The seat cannot be sold twice while the customer is paying, because the booking row is inserted before payment starts.
- A late success after expiry does not confirm a dead booking. The customer is refunded instead.
- The mock gateway can be swapped for a provider's test mode without rewriting booking.
- The notify call can still be lost if this process dies after the payment commit and before the row is marked notified, until the scheduled job runs. The outbox in Step 7 removes that gap.
- Refund and the booking update are not one transaction. A refund that fails while booking is cancelling rolls the cancel back, so the next payment-result or cancel tries again.

## Alternatives considered

- Trust the browser redirect. The return URL is a hint to refresh the page. It is not proof of payment. Rejected.
- Write `CONFIRMED` in the booking request and charge later. The customer would hold a sold seat with no money, or we would have charged them with no booking. Rejected.
- Two-phase commit across `booking_db` and `payment_db`. Locks would span two services for the whole checkout. A crashed coordinator leaves participants in doubt. Rejected.
- Call Razorpay or Stripe for real in this step. We have no provider keys, and the rest of the flow should not depend on one vendor's HTTP shape. The interface is the seam. Rejected for now.
- Kafka now. The step forbids it. The HTTP call plus the retry job is the temporary bridge, and [ADR 0011](0011-internal-service-authentication.md) covers how those internal calls are authenticated.

# booking-service API

Base URL when the service runs locally: `http://localhost:8083`.

Successful JSON uses `application/json`. Errors use `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `ProblemDetail`). A validation error adds an `errors` array of `{field, message}`. A seat conflict adds `takenSeatIds`.

Availability is public. Watching seats over WebSocket is public. Every other endpoint needs `Authorization: Bearer <accessToken>` from `user-service`. Booking checks the signature and the issuer `ticket-booking/user-service`. The user id is the `sub` claim. Booking does not call user-service.

Catalog must be running. Booking calls it at `CATALOG_BASE_URL` (default `http://localhost:8082`). If catalog is down or slower than the timeout, the call is 503 `Catalog is unavailable`. Payment-service must be running at `PAYMENT_BASE_URL` (default `http://localhost:8084`). If it is down when a booking is created, the call is 503 `Payment service is unavailable` and the seats are released.

PowerShell removes quotes inside a curl string. Write the JSON to a file and send it with `curl.exe --data-binary "@file.json"`.

Confirm inserts `PENDING_PAYMENT`. The booking becomes `CONFIRMED` only after payment-service reports success. See [payment-flow](../architecture/payment-flow.md).

## GET /api/v1/shows/{showId}/availability

Public. Every seat of the show. Status is `AVAILABLE`, `HELD`, or `BOOKED`. `BOOKED` wins when a hold key is also present.

The seat list comes from catalog. Hold keys are one Redis `MGET` of the known seat ids. Active booking seats are one query for `booking_seats` where `released_at` is null. A `CONFIRMED` booking shows `BOOKED`. A `PENDING_PAYMENT` booking shows `HELD`. The service does not call Redis `KEYS`. `KEYS` scans the whole keyspace and blocks Redis while it does.

Unknown show is 404. Catalog down is 503.

```json
{"showId":"...","seats":[{"seatId":"...","label":"A-1","seatType":"REGULAR","price":200.00,"status":"AVAILABLE"}]}
```

```text
curl.exe -s http://localhost:8083/api/v1/shows/<show-id>/availability
```

## POST /api/v1/shows/{showId}/holds

Logged in. Body `{ "seatIds": ["..."] }`. From 1 to 10 ids. Duplicates are 400 `Seat ids must be unique`. A seat that is not on this show's screen is 400 `A seat does not belong to this show`.

The show must be `SCHEDULED` and still in the future. Otherwise 409 `Show is not scheduled` or 400 `Show has already started`.

All seats are held, or none are. Taken seats are 409 with `takenSeatIds`. Already booked seats use the same shape and the detail `Some seats are already booked`.

One user has one active hold per show. A new hold replaces the previous one.

201:

```json
{"holdId":"...","showId":"...","seats":[{"seatId":"...","label":"A-1","seatType":"REGULAR","price":200.00}],"totalAmount":400.00,"expiresAt":"...","secondsRemaining":600}
```

`secondsRemaining` is extra context on the response. The hold itself expires at `expiresAt`.

```text
curl.exe -s -D - -o hold.json -X POST http://localhost:8083/api/v1/shows/<show-id>/holds -H "Authorization: Bearer <token>" -H "Content-Type: application/json" --data-binary "@hold-body.json"
```

No token is 401 `Invalid or missing token`.

## GET /api/v1/holds/{holdId}

The owner sees the same body as create, with `secondsRemaining` counted from Redis `TTL`. A missing or expired hold is 410 `Hold expired or not found`. Another user's hold is 404 `Hold not found`.

```text
curl.exe -s http://localhost:8083/api/v1/holds/<hold-id> -H "Authorization: Bearer <token>"
```

## DELETE /api/v1/holds/{holdId}

The owner releases the hold early. 204 and an empty body. The script deletes a seat key only when the value is still this hold id. Someone else's hold is 404. An expired hold is 410.

```text
curl.exe -s -o NUL -w "%{http_code}" -X DELETE http://localhost:8083/api/v1/holds/<hold-id> -H "Authorization: Bearer <token>"
```

## POST /api/v1/bookings

Logged in. Header `Idempotency-Key` is required and must be a UUID. Body `{ "holdId": "..." }`.

The first success is 201. The same user and the same key again is 200 and the same booking id. A different user cannot reuse the key to read that booking; the unique constraint is `(user_id, idempotency_key)`.

The hold must still exist and belong to this user. Missing or expired is 410. A seat that lost the race to the unique index is 409 `Seat already booked`.

The row is `PENDING_PAYMENT`. `expiresAt` is now plus `PAYMENT_TTL` (default 10 minutes). `payment.amount` is rupees. `payment.checkoutUrl` is the mock checkout on payment-service. The Redis hold is released after the insert. The seats stay unavailable because the booking row owns them.

```json
{"bookingId":"...","status":"PENDING_PAYMENT","expiresAt":"...","payment":{"paymentId":"...","checkoutUrl":"http://localhost:8084/mock-gateway/orders/order_.../pay","amount":400.00}}
```

```text
curl.exe -s -D - -o booking.json -X POST http://localhost:8083/api/v1/bookings -H "Authorization: Bearer <token>" -H "Idempotency-Key: <uuid>" -H "Content-Type: application/json" --data-binary "@confirm-body.json"
```

A missing `Idempotency-Key` is 400 `Idempotency-Key is required`.

## GET /api/v1/bookings/me

The caller's bookings, newest first. Query `page` (default 0) and `size` (default 20, max 100).

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
```

```text
curl.exe -s "http://localhost:8083/api/v1/bookings/me?page=0&size=20" -H "Authorization: Bearer <token>"
```

## GET /api/v1/bookings/{id}

The owner, or a token whose `roles` contain `ADMIN`. Anyone else gets 404 `Booking not found`, including a logged-in user who does not own it. 403 would tell them the id exists. 404 does not.

```text
curl.exe -s http://localhost:8083/api/v1/bookings/<booking-id> -H "Authorization: Bearer <token>"
```

## POST /api/v1/bookings/{id}/cancel

The owner only. An admin who is not the owner gets 404, same as a stranger. The show must not have started (catalog `startTime`). After start, 400 `The show has already started`. Already cancelled or expired is 409 `Booking is already cancelled`. A concurrent update that loses `@Version` is 409 `The booking changed while you were updating it`.

A `CONFIRMED` booking asks payment-service to refund before the seats are released. A `PENDING_PAYMENT` booking does not refund yet. If a `PaymentSucceeded` event arrives after the cancel, booking refunds instead of confirming.

Success is 200 and the booking with `status` `CANCELLED`. Seat rows get `released_at`, so availability shows `AVAILABLE`.

```text
curl.exe -s -X POST http://localhost:8083/api/v1/bookings/<booking-id>/cancel -H "Authorization: Bearer <token>"
```

## Status codes used here

| Code | When |
| --- | --- |
| 200 | Repeat confirm with the same idempotency key, a read, or a cancel |
| 201 | New hold or first confirm |
| 204 | Hold released |
| 400 | Validation, missing header, show already started |
| 401 | Missing or bad token |
| 404 | Unknown show, someone else's booking or hold |
| 409 | Seat taken, seat already booked, show not scheduled, already cancelled, ticket not ready, ticket already used, version conflict |
| 410 | Hold expired or missing when the owner asks for it |
| 503 | Catalog, Redis, or payment-service cannot be used right now |

Payment results are not an HTTP route. Booking consumes `payment.events`. See [events](../architecture/events.md).

## GET /api/v1/bookings/{id}/ticket.png

The owner only, and only when the booking is `CONFIRMED`. Anyone else gets 404 `Booking not found`. A booking that is not confirmed is 409 `Ticket is not ready`. The body is a PNG QR code of the signed ticket token stored when the booking was confirmed. The decision is [ADR 0014](../adr/0014-signed-qr-tickets.md).

```text
curl.exe -s -o ticket.png http://localhost:8083/api/v1/bookings/<booking-id>/ticket.png -H "Authorization: Bearer <token>"
```

## POST /api/v1/tickets/check-in

Venue staff, represented by a token whose `roles` contain `ADMIN`. Body:

```json
{"ticketToken":"<signed token>"}
```

A valid token for a `CONFIRMED` booking whose show is today in Asia/Kolkata returns 200:

```json
{"bookingId":"...","checkedInAt":"..."}
```

A second scan is 409 `already used`. A changed payload or a bad signature is 400 `Ticket signature is not valid`. A show that is not today is 400 `This ticket is not for today`. A token that verifies but whose booking is not `CONFIRMED` is 409 `Ticket is not ready`.

```text
curl.exe -s -X POST http://localhost:8083/api/v1/tickets/check-in -H "Authorization: Bearer <admin-token>" -H "Content-Type: application/json" --data-binary "@check-in.json"
```

## WebSocket /ws

Public and read-only. Connect with STOMP to `ws://localhost:8083/ws` and subscribe to `/topic/shows/{showId}/seats`. Send frames are dropped. The browser origin must be in `app.realtime.allowed-origins`.

```json
{"showId":"...","changes":[{"seatId":"...","status":"HELD"}],"occurredAt":"2026-12-11T00:10:00Z"}
```

`status` is `AVAILABLE`, `HELD`, or `BOOKED`. The message is a hint. `GET /availability` is the truth. See [ADR 0016](../adr/0016-live-seat-updates-websocket-stomp.md).

Expired hold keys become `AVAILABLE` only when Redis emits keyspace events (`notify-keyspace-events Ex`). Locally, `app.realtime.configure-keyspace-events` is true and the service runs `CONFIG SET`. That property defaults to false. Managed Redis, including AWS ElastiCache, blocks `CONFIG`. There the flag is set on the Redis parameter group, not by the application.

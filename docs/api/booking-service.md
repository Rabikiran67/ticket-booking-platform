# booking-service API

Base URL when the service runs locally: `http://localhost:8083`.

Successful JSON uses `application/json`. Errors use `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `ProblemDetail`). A validation error adds an `errors` array of `{field, message}`. A seat conflict adds `takenSeatIds`.

Availability is public. Every other endpoint needs `Authorization: Bearer <accessToken>` from `user-service`. Booking checks the signature and the issuer `ticket-booking/user-service`. The user id is the `sub` claim. Booking does not call user-service.

Catalog must be running. Booking calls it at `CATALOG_BASE_URL` (default `http://localhost:8082`). If catalog is down or slower than the timeout, the call is 503 `Catalog is unavailable`.

PowerShell removes quotes inside a curl string. Write the JSON to a file and send it with `curl.exe --data-binary "@file.json"`.

Confirm writes status `CONFIRMED` with no payment. That is temporary until Step 6.

## GET /api/v1/shows/{showId}/availability

Public. Every seat of the show. Status is `AVAILABLE`, `HELD`, or `BOOKED`. `BOOKED` wins when a hold key is also present.

The seat list comes from catalog. Hold keys are one Redis `MGET` of the known seat ids. Booked seats are one query for `booking_seats` where `released_at` is null. The service does not call Redis `KEYS`. `KEYS` scans the whole keyspace and blocks Redis while it does.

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

```json
{"id":"...","showId":"...","status":"CONFIRMED","totalAmount":400.00,"seats":[{"seatId":"...","label":"A-1","seatType":"REGULAR","price":200.00}],"createdAt":"..."}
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

The owner only. An admin who is not the owner gets 404, same as a stranger. The show must not have started (catalog `startTime`). After start, 400 `The show has already started`. Already cancelled is 409 `Booking is already cancelled`. A concurrent update that loses `@Version` is 409 `The booking changed while you were updating it`.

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
| 409 | Seat taken, seat already booked, show not scheduled, already cancelled, version conflict |
| 410 | Hold expired or missing when the owner asks for it |
| 503 | Catalog or Redis cannot be used right now |

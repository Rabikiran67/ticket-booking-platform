# booking-service

Holds seats for 10 minutes, then writes `PENDING_PAYMENT` and asks payment-service to take the money. Two customers do not get the same seat. `CONFIRMED` happens when a `PaymentSucceeded` event arrives while the booking is still pending.

Package root: `com.ticketbooking.booking`. Port `8083`. Database `booking_db`. Redis is the same `tb-redis` catalog uses.

| Package | What it holds |
| --- | --- |
| `hold` | Hold request, the Lua acquire and release calls, and the hold endpoints |
| `booking` | Booking and seat entities, idempotent confirm, and cancel |
| `kafka` | The `payment.events` listener and the dead-letter handler |
| `outbox` | The booking outbox row and the relay that publishes `booking.events` |
| `ticket` | The signed ticket token, the QR PNG, and check-in |
| `availability` | AVAILABLE, HELD, and BOOKED for one show |
| `catalog` | The `@HttpExchange` client and the timeout and 503 mapping |
| `config` | Beans that wire the catalog `RestClient` and load the Lua scripts |
| `security` | JWT checks copied from catalog. See [ADR 0007](../../docs/adr/0007-shared-jwt-validation-across-services.md) |
| `common` | `PageResponse` and the `ProblemDetail` handler |

The two-layer seat rule is [ADR 0008](../../docs/adr/0008-seat-holds-with-redis-lua-and-db-unique-index.md). The catalog call is [ADR 0009](../../docs/adr/0009-sync-http-from-booking-to-catalog.md). The sequence is [booking-flow](../../docs/architecture/booking-flow.md).

## Run it

From the repository root, with Docker running and catalog already up:

```text
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE booking_db"
$env:JWT_SECRET = "<the secret from .env>"
$env:INTERNAL_API_KEY = "<the same key payment-service uses>"
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
$env:TICKET_SIGNING_SECRET = "<at least 32 bytes>"
mvnw.cmd -pl services/booking-service spring-boot:run
```

`CREATE DATABASE` is only needed when the Postgres volume already existed. The init script `infra/docker/postgres/init/02-create-booking-db.sql` runs on an empty data directory. It does not run again on `tb-postgres-data`. The command adds a database. It does not delete `user_db` or `catalog_db`.

Spring Boot does not read `.env`. Set `JWT_SECRET`, `INTERNAL_API_KEY`, `KAFKA_BOOTSTRAP_SERVERS`, and `TICKET_SIGNING_SECRET` in the terminal that starts the service. Optional: `CATALOG_BASE_URL` (default `http://localhost:8082`), `PAYMENT_BASE_URL` (default `http://localhost:8084`), `HOLD_TTL` (default `PT10M`), and `PAYMENT_TTL` (default `PT10M`).

Defaults if the environment is unset: database `jdbc:postgresql://localhost:5432/booking_db`, user `postgres`, password `postgres`, Redis `localhost:6379`.

Hold expiry publishes `AVAILABLE` when Redis keyspace notifications include `Ex`. The local profile sets `app.realtime.configure-keyspace-events` to true, which runs `CONFIG SET` at startup. The default is false. ElastiCache and other managed Redis servers reject `CONFIG`; set `notify-keyspace-events` to `Ex` in the Redis parameter group instead.

On macOS or Linux, `export JWT_SECRET=...` and use `./mvnw`.

## Redis keys

| Key | Value | TTL |
| --- | --- | --- |
| `hold:{showId}:{seatId}` | hold id | `HOLD_TTL` |
| `holdinfo:{holdId}` | JSON: user, show, seats, prices, total, expiry | same |
| `userhold:{userId}:{showId}` | hold id | same |

`hold.lua` writes all of them or none of the seat keys. `release.lua` deletes a seat key only when the value is still this hold id.

## Endpoints

| Method | Path | Who can call it |
| --- | --- | --- |
| GET | `/api/v1/shows/{showId}/availability` | Public |
| POST | `/api/v1/shows/{showId}/holds` | Logged in |
| GET | `/api/v1/holds/{holdId}` | The owner |
| DELETE | `/api/v1/holds/{holdId}` | The owner |
| POST | `/api/v1/bookings` | Logged in, with `Idempotency-Key` |
| GET | `/api/v1/bookings/me` | Logged in |
| GET | `/api/v1/bookings/{id}` | Owner or `ADMIN` |
| POST | `/api/v1/bookings/{id}/cancel` | The owner, before the show starts |
| GET | `/actuator/health` | Public |
| GET | `/actuator/info` | Public |

Bodies and curl examples are in [docs/api/booking-service.md](../../docs/api/booking-service.md).

## Tests

```text
mvnw.cmd -pl services/booking-service verify
```

`BookingServiceIT` starts PostgreSQL and Redis with Testcontainers and a small catalog stub. The headline test starts 50 threads on one seat, 20 times. Exactly one hold is 201 and the other 49 are 409. `BookingExpiryIT` uses `app.hold.ttl=PT2S` so a hold can expire during the test.

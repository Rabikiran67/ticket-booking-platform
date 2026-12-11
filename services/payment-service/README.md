# payment-service

Takes payment for one booking and publishes the result on `payment.events`. The gateway is an interface. The running implementation is a mock that behaves like Razorpay or Stripe: an order, a checkout call, and a delayed signed webhook. No real provider keys.

Package root: `com.ticketbooking.payment`. Port `8084`. Database `payment_db`.

| Package | What it holds |
| --- | --- |
| `payment` | The payment row, idempotent create, and the owner read |
| `gateway` | `PaymentGateway`. A later Razorpay test gateway would live beside the mock |
| `gateway.mock` | Checkout `POST /mock-gateway/orders/{id}/pay` and the delayed webhook |
| `webhook` | Signature check, `processed_webhook_events`, and the status change |
| `refund` | Refund row and the compensating refund |
| `outbox` | The payment outbox row and the relay that publishes `payment.events` |
| `kafka` | The topic beans |
| `internal` | Routes booking-service calls: create a payment, and refund |
| `security` | JWT on user routes, and `X-Internal-Api-Key` on `/internal/**` |
| `common` | Minor-unit money, HMAC helpers, and `ProblemDetail` |
| `config` | The mock delay settings |

The saga is [ADR 0010](../../docs/adr/0010-payment-saga-with-mock-gateway.md). The shared key is [ADR 0011](../../docs/adr/0011-internal-service-authentication.md). The sequence is [payment-flow](../../docs/architecture/payment-flow.md).

## Run it

From the repository root, with Docker running. Create the database when the Postgres volume already exists. The init script `infra/docker/postgres/init/03-create-payment-db.sql` runs only on an empty data directory.

```text
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE payment_db"
$env:JWT_SECRET = "<the secret from .env>"
$env:PAYMENT_WEBHOOK_SECRET = "<a long random string>"
$env:INTERNAL_API_KEY = "<the same key booking-service uses>"
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
mvnw.cmd -pl services/payment-service spring-boot:run
```

`CREATE DATABASE` adds `payment_db`. It does not delete `user_db`, `catalog_db`, or `booking_db`.

Spring Boot does not read `.env`. Set the variables in the terminal that starts the service. Booking-service must use the same `INTERNAL_API_KEY` and the same `JWT_SECRET`.

Optional: `PAYMENT_DB_URL` (default `jdbc:postgresql://localhost:5432/payment_db`). Payment-service does not call booking-service. The result is an outbox row.

Amounts in the database are paise (`amount_minor`), not rupees.

On macOS or Linux, `export` the variables and use `./mvnw`.

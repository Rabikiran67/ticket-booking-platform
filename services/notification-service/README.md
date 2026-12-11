# notification-service

Emails the customer when a booking is confirmed, cancelled, or expired. It has no public booking API. The only HTTP surface is actuator health and info.

Package root: `com.ticketbooking.notification`. Port `8085`. Database `notification_db`.

| Package | What it holds |
| --- | --- |
| `kafka` | The `booking.events` listener, the parser, and the dead-letter handler |
| `mail` | The Thymeleaf ticket, the QR attachment, and the `notifications` row |

It consumes `booking.events` in the group `notification-service`. `BookingConfirmed` is an HTML email with the QR inline and attached as `ticket-<bookingId>.png`. `BookingCancelled` and `BookingExpired` are a short plain email that says whether a refund is on its way. The event already carries the venue, the seats, and the token. This service does not call booking, catalog, or user-service. See [ADR 0013](../../docs/adr/0013-event-contracts-and-versioning.md).

`notifications.event_id` is unique. A second delivery of the same event does not send a second email. Mail goes to Mailpit in local development (`MAIL_HOST`, `MAIL_PORT`, default `localhost:1025`). Nothing is sent to a real inbox.

## Run it

From the repository root, with Kafka and Mailpit up. Create the database when the Postgres volume already exists. The init script `infra/docker/postgres/init/04-create-notification-db.sql` runs only on an empty data directory.

```text
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE notification_db"
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
$env:MAIL_HOST = "localhost"
$env:MAIL_PORT = "1025"
mvnw.cmd -pl services/notification-service spring-boot:run
```

`CREATE DATABASE` adds `notification_db`. It does not delete the other databases.

Open the inbox at `http://localhost:8025`. Health is `http://localhost:8085/actuator/health`.

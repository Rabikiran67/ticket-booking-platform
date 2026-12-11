# Services

`user-service`, `catalog-service`, `booking-service`, `payment-service`, and `notification-service` are running. The gateway folder is empty until its week.

- **api-gateway** — The HTTP entry point that routes client requests to the services below.
- **user-service** — Sign up, log in, and JWTs. Port 8081. Database `user_db`.
- **catalog-service** — Movies, events, venues, screens, seats, shows, and prices. Port 8082. Database `catalog_db`. Redis caches browse pages.
- **booking-service** — Seat holds and bookings that wait for payment. Port 8083. Database `booking_db`. Redis holds the seats. See [ADR 0008](../docs/adr/0008-seat-holds-with-redis-lua-and-db-unique-index.md).
- **payment-service** — Mock gateway, signed webhooks, and refunds. Port 8084. Database `payment_db`. See [ADR 0010](../docs/adr/0010-payment-saga-with-mock-gateway.md).
- **notification-service** — Ticket emails with a QR code, driven by `booking.events`. Port 8085. Database `notification_db`. See [its README](notification-service/README.md).

How they fit together is described in the [architecture overview](../docs/architecture/overview.md).

# Services

`user-service` and `catalog-service` are running. The other folders are empty until their week.

- **api-gateway** — The HTTP entry point that routes client requests to the services below.
- **user-service** — Sign up, log in, and JWTs. Port 8081. Database `user_db`.
- **catalog-service** — Movies, events, venues, screens, seats, shows, and prices. Port 8082. Database `catalog_db`. Redis caches browse pages.
- **booking-service** — Seat holds and confirmed bookings.
- **payment-service** — Payment for a booking.
- **notification-service** — Ticket and other booking messages, driven by Kafka events.

How they fit together is described in the [architecture overview](../docs/architecture/overview.md).

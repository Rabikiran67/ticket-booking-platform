# Services

These folders are empty on purpose. Each line is the job that service will own when its week arrives.

- **api-gateway** — The HTTP entry point that routes client requests to the services below.
- **user-service** — Sign up, log in, and JWTs.
- **catalog-service** — Movies, events, venues, and shows.
- **booking-service** — Seat holds and confirmed bookings.
- **payment-service** — Payment for a booking.
- **notification-service** — Ticket and other booking messages, driven by Kafka events.

How they fit together is described in the [architecture overview](../docs/architecture/overview.md).

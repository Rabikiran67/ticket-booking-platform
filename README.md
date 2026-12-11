# SeatSync

SeatSync is an event and movie ticket booking platform. It is a portfolio project about one hard problem: thousands of people trying to book the same seat at the same time, and a system that must sell that seat only once.

A customer will browse movies and live events, pick seats, hold them for a short time, pay, and receive a ticket. Behind that simple flow, separate services will own accounts, the catalog, bookings, payments, and notifications, and they will talk to each other through an API gateway, Redis, and Kafka.

`user-service`, `catalog-service`, `booking-service`, and `payment-service` run. A client can register, log in, and browse events, venues, and shows without an account. An admin token can change the catalog. A logged-in user can hold seats, start a booking, and pay through the mock gateway. The booking stays pending until a signed webhook says the payment succeeded.

## The problem

When a popular show goes on sale, many people click the same seat in the same second. If the system only checks "is this seat free?" and then saves the booking a moment later, two customers can both pass the check. Both pay. The seat has been sold twice.

SeatSync is designed so that a chosen seat is held for one customer before anyone pays. The hold expires. Payment confirms the booking, or the seat goes back on sale. A later load test will try to prove that two successful bookings for the same seat cannot happen.

## Key features

- Sign up, log in, and receive a JWT from `user-service`.
- Browse movies, events, venues, and shows in `catalog-service`.
- Hold seats and confirm bookings in `booking-service`.
- Pay for a booking through `payment-service`.
- Send the ticket and other booking messages from `notification-service`.
- Enter the system through one `api-gateway`.
- Hold seats in Redis for 10 minutes, and use Redis as a cache.
- Publish events between services with Kafka.
- Show a live seat map in the browser over WebSockets.
- Issue a QR code on the ticket.
- Search in plain English, for example: "comedy shows in Bangalore this weekend under 500".

## Planned tech stack

| Area | Choice |
| --- | --- |
| Language and framework | Java 21, Spring Boot 4.1 |
| Services | `api-gateway`, `user-service`, `catalog-service`, `booking-service`, `payment-service`, `notification-service` |
| Database | PostgreSQL |
| Seat holds and cache | Redis |
| Events between services | Kafka |
| Frontend | React, TypeScript, Vite, Tailwind, TanStack Query |
| Live seat map | WebSockets |
| Tickets | QR code |
| Search | Plain-English AI search |
| Build and delivery | Docker, Kubernetes, GitHub Actions, AWS |
| Load test | Prove that a seat is never booked twice |

## Repository structure

```text
ticket-booking-platform/
├── README.md
├── CONTRIBUTING.md
├── LICENSE
├── .gitignore
├── .editorconfig
├── .env.example
├── docs/
│   ├── README.md
│   ├── architecture/
│   ├── adr/
│   ├── daily-log/
│   ├── api/
│   └── diagrams/
├── services/
│   ├── api-gateway/
│   ├── user-service/
│   ├── catalog-service/
│   ├── booking-service/
│   ├── payment-service/
│   └── notification-service/
├── frontend/
├── infra/
│   ├── docker/
│   └── k8s/
├── load-tests/
└── .github/
    ├── workflows/
    └── pull_request_template.md
```

## Project status

Week 1 is done: `user-service` stores accounts, issues a 15 minute JWT, and checks roles. Week 2 is done: `catalog-service` and the Redis browse cache. Week 3 is done: `booking-service` holds seats in Redis and writes the booking. Week 4 is done: `payment-service` takes a mock payment, and the booking waits in `PENDING_PAYMENT` until the webhook. Week 5 is done: Kafka, a transactional outbox, and `notification-service` email a signed QR ticket. Week 6 is done: the React app covers sign-in and browsing. Week 7 is done: the seat map, checkout, the mock payment, the QR ticket, and live seat colours over WebSockets. Week 8 is done: plain-English search. The model only extracts filters. The catalog search returns the events. The home page has an "Ask in plain English" box with example chips.

- [x] Week 1 — `user-service` and JWT
- [x] Week 2 — `catalog-service` and Redis
- [x] Week 3 — Bookings with Redis seat holds
- [x] Week 4 — Payments
- [x] Week 5 — Kafka and notifications
- [x] Week 6 — React frontend
- [x] Week 7 — WebSocket seat map
- [x] Week 8 — Plain-English AI search
- [ ] Week 9 — Docker, Kubernetes, GitHub Actions, AWS, and the load test

### Later / backlog

- Refresh tokens
- Login with Google (OAuth2)
- RS256 and a public-key endpoint (JWKS), checked at the API gateway

## Run locally

Docker Desktop must be running. Copy the env template once. `.env` is gitignored, so the copy stays on your machine.

```text
copy .env.example .env
docker compose --env-file .env -f infra/docker/docker-compose.yml up -d
```

That starts PostgreSQL (`tb-postgres`), Redis (`tb-redis`), Kafka (`tb-kafka` on port 9092), Kafka UI (`http://localhost:8090`), and Mailpit (SMTP 1025, inbox `http://localhost:8025`). Mailpit keeps every message on this machine. Nothing is sent to a real address.

Generate a JWT secret and put it in `.env` as `JWT_SECRET`. `openssl rand -base64 48` is the command. The secret must be at least 32 bytes. Spring Boot does not read `.env` by itself, so set it in the same terminal before starting a service.

Postgres init scripts run only when the data directory is empty. If `tb-postgres-data` already existed, a new database script does not run. Create the databases without deleting the volume:

```text
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE catalog_db"
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE booking_db"
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE payment_db"
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE notification_db"
```

The local catalog seed used to be a versioned `V2` migration. It is now the repeatable file `R__seed_local_catalog.sql`. A database that already recorded the old `V2` seed will refuse to start, because Flyway remembers a version the files no longer have. `catalog_db` on this laptop holds only seed data. Drop it and create it again, then start catalog with the `local` profile so Flyway runs `V1`, `V2` (the overlap constraint), and the seed:

```text
docker exec tb-postgres psql -U postgres -c "DROP DATABASE catalog_db"
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE catalog_db"
```

Do not run `DROP DATABASE` in production. It deletes the venues, shows, and the Flyway history. Production migrations only move forward. A repeatable seed is for a laptop. Production data is inserted by the admin API, not by a seed file.

`user-service` (port 8081):

```text
$env:JWT_SECRET = "<the secret from .env>"
$env:JWT_EXPIRY = "PT15M"
mvnw.cmd -pl services/user-service spring-boot:run
```

`catalog-service` (port 8082). The `local` profile loads the seed data. Catalog reads the same `JWT_SECRET` and does not issue tokens.

```text
$env:JWT_SECRET = "<the secret from .env>"
mvnw.cmd -pl services/catalog-service spring-boot:run "-Dspring-boot.run.profiles=local"
```

`booking-service` (port 8083). It uses the same `JWT_SECRET` and the same Redis. Catalog must already be up, because booking asks it for the show and the seats. It calls payment-service to create the payment. Payment results arrive on Kafka. `TICKET_SIGNING_SECRET` signs the QR token.

```text
$env:JWT_SECRET = "<the secret from .env>"
$env:INTERNAL_API_KEY = "<shared with payment-service>"
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
$env:TICKET_SIGNING_SECRET = "<at least 32 bytes>"
mvnw.cmd -pl services/booking-service spring-boot:run
```

`payment-service` (port 8084). Same `JWT_SECRET` and the same `INTERNAL_API_KEY`. `PAYMENT_WEBHOOK_SECRET` signs the mock webhook. This is not a real provider key. The webhook writes an outbox row. It does not call booking over HTTP.

```text
$env:JWT_SECRET = "<the secret from .env>"
$env:INTERNAL_API_KEY = "<shared with booking-service>"
$env:PAYMENT_WEBHOOK_SECRET = "<a long random string>"
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
mvnw.cmd -pl services/payment-service spring-boot:run
```

`notification-service` (port 8085). It reads `booking.events` and sends mail to Mailpit.

```text
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:9092"
$env:MAIL_HOST = "localhost"
$env:MAIL_PORT = "1025"
mvnw.cmd -pl services/notification-service spring-boot:run
```

The browser app:

```text
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` to the services, so start user, catalog, booking, and payment first. For Swagger (`/v3/api-docs` and `/swagger-ui.html`) start a service with the `local` profile. The docs are off on every other profile.

### Screenshots

At a desktop width the home page is fibre paper, the wordmark `House`, a city select, and one amber search control. The hero is "On in Bengaluru" with Movies, Concerts, Comedy, Sports, and Theatre as chips, then the week's event cards. The event page puts the title beside a poster block, a seven-day strip, and each venue's show times. Login is a single form. Dark mode is the same layout on a warm black ground with an amber Sign in button. A narrow width stacks the header and the poster above the title.

The seat map is a grid of buttons under a "Screen this way" rule, with a sticky bar for the selection. Held seats are striped. Booked seats are crossed. Open the same show in a second window: a hold in the first turns that seat held in the second without a reload. Checkout counts down. The test gateway says "no real money". A confirmed booking shows the QR ticket.

On macOS or Linux, use `export` and `./mvnw`. The wrapper downloads Maven on first use. You do not install Maven yourself.

Then open `http://localhost:8081/api/v1/ping`, `http://localhost:8082/api/v1/cities`, `http://localhost:8083/actuator/health`, `http://localhost:8084/actuator/health`, `http://localhost:8085/actuator/health`, Kafka UI at `http://localhost:8090`, and Mailpit at `http://localhost:8025`. Register and login calls are in [the user-service API doc](docs/api/user-service.md). Browse and admin calls are in [the catalog-service API doc](docs/api/catalog-service.md). Holds and bookings are in [the booking-service API doc](docs/api/booking-service.md). Payments are in [the payment-service API doc](docs/api/payment-service.md).

The placeholders in `.env.example` are for this local PostgreSQL only: database `user_db`, user `postgres`, password `postgres`. `JWT_SECRET` in that file is empty on purpose. Replace the database password if you run anything other than this laptop database.

## Documentation

- [Documentation index](docs/README.md)
- [Architecture overview](docs/architecture/overview.md)
- [Authentication](docs/architecture/authentication.md)
- [user-service API](docs/api/user-service.md)
- [catalog-service API](docs/api/catalog-service.md)
- [booking-service API](docs/api/booking-service.md)
- [Catalog data model](docs/architecture/catalog-data-model.md)
- [Booking flow](docs/architecture/booking-flow.md)
- [Payment flow](docs/architecture/payment-flow.md)
- [payment-service API](docs/api/payment-service.md)
- [Architecture decision records](docs/adr/README.md)
- [Daily log](docs/daily-log/2026-12-10.md)
- [Contributing](CONTRIBUTING.md)

## License

[MIT](LICENSE). Copyright (c) 2026 Rabi.

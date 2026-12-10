# SeatSync

SeatSync is an event and movie ticket booking platform. It is a portfolio project about one hard problem: thousands of people trying to book the same seat at the same time, and a system that must sell that seat only once.

A customer will browse movies and live events, pick seats, hold them for a short time, pay, and receive a ticket. Behind that simple flow, separate services will own accounts, the catalog, bookings, payments, and notifications, and they will talk to each other through an API gateway, Redis, and Kafka.

`user-service` runs. A client can register, log in, receive a JWT, and call a protected endpoint with it. The other services are not built yet.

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

Week 1 is the skeleton. Week 2 is in place: `user-service` stores accounts, issues a 15 minute JWT, and checks roles. Refresh tokens and the other services are still ahead.

- [x] Week 1 — Repository setup and documentation
- [x] Week 2 — `user-service`: sign up, log in, JWT, and role checks
- [ ] Week 3 — `catalog-service`: movies, events, venues, and shows
- [ ] Week 4 — Bookings with Redis seat holds
- [ ] Week 5 — Payments
- [ ] Week 6 — Kafka and notifications
- [ ] Week 7 — React frontend
- [ ] Week 8 — WebSocket seat map and QR tickets
- [ ] Week 9 — Plain-English AI search
- [ ] Week 10 — Docker, Kubernetes, GitHub Actions, AWS, and the load test

## Run locally

Docker Desktop must be running. Copy the env template once. `.env` is gitignored, so the copy stays on your machine.

```text
copy .env.example .env
docker compose --env-file .env -f infra/docker/docker-compose.yml up -d
```

Generate a JWT secret and put it in `.env` as `JWT_SECRET`. `openssl rand -base64 48` is the command. The secret must be at least 32 bytes. Spring Boot does not read `.env` by itself, so set it in the same terminal before starting the service:

```text
$env:JWT_SECRET = "<the secret from .env>"
$env:JWT_EXPIRY = "PT15M"
mvnw.cmd -pl services/user-service spring-boot:run
```

On macOS or Linux, use `export JWT_SECRET=...` and `./mvnw` instead of `mvnw.cmd`. The wrapper downloads Maven on first use. You do not install Maven yourself.

Then open `http://localhost:8081/api/v1/ping` and `http://localhost:8081/actuator/health`. Register and login calls are in [the user-service API doc](docs/api/user-service.md).

The placeholders in `.env.example` are for this local PostgreSQL only: database `user_db`, user `postgres`, password `postgres`. `JWT_SECRET` in that file is empty on purpose. Replace the database password if you run anything other than this laptop database.

## Documentation

- [Documentation index](docs/README.md)
- [Architecture overview](docs/architecture/overview.md)
- [Authentication](docs/architecture/authentication.md)
- [user-service API](docs/api/user-service.md)
- [Architecture decision records](docs/adr/README.md)
- [Daily log](docs/daily-log/2026-12-10.md)
- [Contributing](CONTRIBUTING.md)

## License

[MIT](LICENSE). Copyright (c) 2026 Rabi.

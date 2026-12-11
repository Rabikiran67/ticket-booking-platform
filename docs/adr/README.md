# Architecture decision records

An Architecture Decision Record (ADR) is a short document that captures one important technical decision, the context that forced it, and the consequences of the choice.

We write an ADR when a later reader would otherwise have to guess why the repository looks the way it does. We do not write an ADR for formatting, naming a local variable, or a choice that is cheap to change tomorrow.

ADRs in this folder are numbered and kept. When a decision changes, we add a new ADR that supersedes the old one. We leave the old file in place so the history of the decision stays readable.

## How to add one

1. Copy [0000-adr-template.md](0000-adr-template.md).
2. Name the file `NNNN-short-title.md`, using the next number.
3. Fill in every section. Status starts as `Proposed` and becomes `Accepted` when the decision is in force.
4. Add the new file to the list below.

## Records

| ADR | Title | Status |
| --- | --- | --- |
| [0000](0000-adr-template.md) | ADR template | Template |
| [0001](0001-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [0002](0002-monorepo-with-microservices.md) | Monorepo for services and the frontend | Accepted |
| [0003](0003-maven-multi-module-and-spring-boot-4.md) | Maven multi-module build on Spring Boot 4.1 and Java 21 | Accepted |
| [0004](0004-database-per-service-with-flyway.md) | One database per service, changed only by Flyway | Accepted |
| [0005](0005-stateless-jwt-authentication.md) | Stateless JWT authentication | Accepted |
| [0006](0006-redis-cache-aside-for-catalog.md) | Redis cache-aside for the catalog | Accepted |
| [0007](0007-shared-jwt-validation-across-services.md) | Shared JWT validation across services | Accepted |
| [0008](0008-seat-holds-with-redis-lua-and-db-unique-index.md) | Seat holds with Redis Lua and a database unique index | Accepted |
| [0009](0009-sync-http-from-booking-to-catalog.md) | Synchronous HTTP from booking-service to catalog-service | Accepted |
| [0010](0010-payment-saga-with-mock-gateway.md) | Payment saga with a mock gateway | Accepted |
| [0011](0011-internal-service-authentication.md) | Internal service authentication with a shared API key | Accepted |
| [0012](0012-kafka-with-transactional-outbox.md) | Kafka with a transactional outbox | Accepted |
| [0013](0013-event-contracts-and-versioning.md) | Event contracts and versioning | Accepted |
| [0014](0014-signed-qr-tickets.md) | Signed QR tickets | Accepted |
| [0015](0015-frontend-stack-and-design-system.md) | Frontend stack and design system | Accepted |
| [0016](0016-live-seat-updates-websocket-stomp.md) | Live seat updates over WebSocket and STOMP | Accepted |
| [0017](0017-ai-search-intent-extraction.md) | AI search extracts filters, then the catalog search runs | Accepted |

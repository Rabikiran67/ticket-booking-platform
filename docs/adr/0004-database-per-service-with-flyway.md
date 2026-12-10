# ADR 0004: One database per service, changed only by Flyway

## Status

Accepted

## Date

2026-12-10

## Context

`user-service` needs a durable place to store accounts. Later services will need their own data: the catalog, bookings, and payments. If they share one database and one schema, a change to bookings can break users, and one service can read another service's tables instead of calling an API.

Hibernate can also create or alter tables on startup through `spring.jpa.hibernate.ddl-auto`. `update` is convenient on a laptop and dangerous in a shared environment: the change is not reviewed, not repeatable, and not the same on every machine.

## Decision

Each service that stores data owns its own PostgreSQL database. `user-service` owns `user_db`. Later services will get their own databases. They do not share tables.

Schema changes live in Flyway migrations under `src/main/resources/db/migration`. Files are named `V1__description.sql`, `V2__description.sql`, and so on. Flyway runs them in order at startup and records them in `flyway_schema_history`.

`spring.jpa.hibernate.ddl-auto` is `validate`. Hibernate checks that the Java entities match the tables Flyway created. It does not create or alter tables. If they disagree, the service refuses to start.

## Consequences

- A schema change is a SQL file in git. Reviewers can read it. A new environment gets the same tables by starting the service.
- An edited migration that has already run will not be re-applied. The next change is a new version file.
- `ddl-auto: validate` fails fast when an entity and a table drift apart. That failure is the point.
- Local development needs PostgreSQL running before `user-service` starts. Testcontainers starts a throwaway PostgreSQL for the integration test, so `mvnw clean verify` does not use the local `user_db`.
- The operational cost is one database per service. For this project that is a few small databases on one PostgreSQL server, not a separate server per service.

## Alternatives considered

- **One shared database for every service.** Simpler to run, and it invites services to join each other's tables. That hides the boundaries the services are supposed to have.
- **`ddl-auto: update` or `create`.** Fine for a demo that is thrown away. It does not produce a reviewed history, and it can change a real database on startup.
- **Hand-written SQL with no Flyway.** The same scripts, without a record of which script ran on which database. `flyway_schema_history` is that record.

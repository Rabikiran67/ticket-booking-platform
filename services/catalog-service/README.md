# catalog-service

Owns what a customer browses before booking: cities, venues, screens, seats, events, shows, and prices. Seat holds and bookings are not here. They belong to `booking-service`.

Package root: `com.ticketbooking.catalog`. Port `8082`.

| Package | What it holds |
| --- | --- |
| `event` | Events, search, and the admin event endpoints |
| `venue` | Venues, screens, seats, and the admin venue endpoint |
| `show` | Shows, prices, seat layout, overlap checks, and cancel |
| `city` | Distinct cities |
| `security` | The copied JWT resource-server setup. See [ADR 0007](../../docs/adr/0007-shared-jwt-validation-across-services.md) |
| `common` | `PageResponse` and the `ProblemDetail` handler |
| `config` | Redis cache manager and the fail-open error handler |

## Run it

From the repository root, with Docker running:

```text
docker compose --env-file .env -f infra/docker/docker-compose.yml up -d
docker exec tb-postgres psql -U postgres -c "CREATE DATABASE catalog_db"
```

`CREATE DATABASE` is only needed when the Postgres volume already existed before `catalog_db` was added. Init scripts run on an empty data directory. They do not run again on `tb-postgres-data`. The command adds a database. It does not delete `user_db`.

Catalog checks the same `JWT_SECRET` as user-service. Spring Boot does not read `.env`. In the terminal that starts the service:

```text
$env:JWT_SECRET = "<the secret from .env>"
mvnw.cmd -pl services/catalog-service spring-boot:run "-Dspring-boot.run.profiles=local"
```

The `local` profile adds `classpath:db/seed` to Flyway and turns SQL logging on. Without it, the schema still migrates and the seed does not load.

On macOS or Linux, `export JWT_SECRET=...` and use `./mvnw`.

Defaults if the environment is unset: database `jdbc:postgresql://localhost:5432/catalog_db`, user `postgres`, password `postgres`, Redis `localhost:6379`.

## Endpoints

| Method | Path | Who can call it |
| --- | --- | --- |
| GET | `/api/v1/cities` | Public |
| GET | `/api/v1/events` | Public |
| GET | `/api/v1/events/{id}` | Public |
| GET | `/api/v1/events/{id}/shows` | Public |
| GET | `/api/v1/shows/{id}` | Public |
| GET | `/api/v1/shows/{id}/seats` | Public |
| POST, PUT, DELETE | `/api/v1/admin/events` | Role `ADMIN` |
| POST | `/api/v1/admin/venues` | Role `ADMIN` |
| POST | `/api/v1/admin/shows` | Role `ADMIN` |
| PATCH | `/api/v1/admin/shows/{id}/cancel` | Role `ADMIN` |
| GET | `/actuator/health` | Public |
| GET | `/actuator/info` | Public |

Request and response bodies are in [docs/api/catalog-service.md](../../docs/api/catalog-service.md). The tables are in [the data model](../../docs/architecture/catalog-data-model.md). Caching is in [ADR 0006](../../docs/adr/0006-redis-cache-aside-for-catalog.md).

## Tests

```text
mvnw.cmd -pl services/catalog-service verify
```

`CatalogServiceIT` starts PostgreSQL and Redis with Testcontainers. `EventSearchRepositoryTest` is a `@DataJpaTest` for the search filters. The cache test spies on `EventRepository` and expects one `findById` for two GETs of the same event.

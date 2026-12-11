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
| `ai` | Plain-English search. The model returns filters. Search returns events. |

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

The `local` profile adds `classpath:db/seed` to Flyway and turns SQL logging on. Without it, the schema still migrates and the seed does not load. The seed file is the repeatable migration `R__seed_local_catalog.sql`. It uses fixed ids and `ON CONFLICT DO NOTHING`, so a checksum change can run it again without inserting a second copy. It does not refresh rows that are already there. A database that still has the old versioned seed (`V2`) in `flyway_schema_history` must be dropped and created again. That is safe here because the database holds only seed data. Do not drop a production database to fix a migration history. Production only applies new forward migrations.

`V2__prevent_overlapping_shows.sql` adds the exclusion constraint `shows_no_scheduled_overlap`. Creating a show still counts overlapping rows first and returns a clear 409. If two creates pass that count together, the constraint rejects the second insert and the API returns the same 409.

On macOS or Linux, `export JWT_SECRET=...` and use `./mvnw`.

## Plain-English search

Install [Ollama](https://ollama.com), then pull a small model that returns JSON. `llama3.2:3b` is about 2 GB on disk and needs roughly 4 to 6 GB of RAM. Thinking models such as Qwen3 return reasoning text instead of JSON, so do not use those here.

```text
ollama pull llama3.2:3b
```

The `local` profile includes `ai-ollama`. Environment variables, also listed in `.env.example`:

| Variable | Meaning |
| --- | --- |
| `OLLAMA_BASE_URL` | Default `http://localhost:11434`. |
| `AI_MODEL` | Default `llama3.2:3b`. For the optional Anthropic profile, set a small Claude model. |
| `AI_TIMEOUT` | Default `5s`. After this, the search falls back to a keyword query. |
| `ANTHROPIC_API_KEY` | Empty unless you start with the `ai-anthropic` profile. Never commit a real key. |

The golden-set evaluation calls the local model and is not part of `mvn verify`:

```text
.\mvnw.cmd -pl services/catalog-service verify "-Dgroups=ai-eval"
```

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

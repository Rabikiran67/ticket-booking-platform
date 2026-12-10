# user-service

Owns accounts for the ticket booking platform. This step only proves the service starts, migrates its own PostgreSQL database, and answers a health-style ping. Sign up, log in, and JWT are not built yet.

Package root: `com.ticketbooking.user`.

| Package | What it holds now |
| --- | --- |
| `ping` | `GET /api/v1/ping` |
| `user` | The `users` table, the `User` entity, and `UserRepository` |
| `auth` | Empty. Login will live here later. |
| `common` | Empty. Shared code inside this service will live here later. |

## Run it

From the repository root, with Docker running:

```text
copy .env.example .env
docker compose --env-file .env -f infra/docker/docker-compose.yml up -d
mvnw.cmd -pl services/user-service spring-boot:run
```

On macOS or Linux, `./mvnw` is the same wrapper. The service listens on port `8081`. It reads `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. If those are unset, it uses `jdbc:postgresql://localhost:5432/user_db` with user `postgres` and password `postgres`, which match the local placeholders in `.env.example`.

`.env` stays on your machine. It is gitignored.

## Endpoints

| Method | Path | Body |
| --- | --- | --- |
| GET | `/api/v1/ping` | `{"service":"user-service","status":"UP","timestamp":"..."}` |
| GET | `/actuator/health` | `{"status":"UP"}` when the database is reachable |
| GET | `/actuator/info` | Application info. Other actuator endpoints are not exposed. |

## Database

Flyway migration `V1__create_users_table.sql` creates `users` in database `user_db`. Hibernate is set to `ddl-auto: validate`, so it checks the entity against that table and does not change it. See [ADR 0004](../../docs/adr/0004-database-per-service-with-flyway.md).

## Tests

```text
mvnw.cmd clean verify
```

`PingControllerTest` loads only the web slice. Surefire runs it because the class name ends in `Test`.

`UserServiceApplicationIT` starts PostgreSQL in Testcontainers, runs Flyway, and saves a user. The name ends in `IT`, so the Failsafe plugin runs it during `verify`. Surefire would skip that file.

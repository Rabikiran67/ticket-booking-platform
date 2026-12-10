# user-service

Owns accounts for the ticket booking platform. A client can register, log in, and call protected endpoints with a JWT. Refresh tokens, and login with Google, are not part of this service yet.

Package root: `com.ticketbooking.user`.

| Package | What it holds |
| --- | --- |
| `ping` | `GET /api/v1/ping` |
| `auth` | Register and login: controller, service, and request records |
| `user` | The `users` table, `User`, `UserRepository`, `/users/me`, and the admin list |
| `security` | `SecurityConfig`, JWT properties, the token service, encoder, and decoder |
| `common` | `ProblemDetail` error handler and the exceptions it maps |

## Run it

From the repository root, with Docker running:

```text
copy .env.example .env
docker compose --env-file .env -f infra/docker/docker-compose.yml up -d
```

Generate a secret with `openssl rand -base64 48` and set `JWT_SECRET` in `.env`. It must be at least 32 bytes or the process stops at startup. Spring Boot does not load `.env` for you. In the terminal that starts the service:

```text
$env:JWT_SECRET = "<the secret from .env>"
$env:JWT_EXPIRY = "PT15M"
mvnw.cmd -pl services/user-service spring-boot:run
```

On macOS or Linux, `export` the same variables and use `./mvnw`. The service listens on port `8081`.

Database settings are `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. If those are unset, it uses `jdbc:postgresql://localhost:5432/user_db` with user `postgres` and password `postgres`.

`.env` stays on your machine. It is gitignored. The test secret lives only in `src/test/resources/application-test.yml`.

## Endpoints

| Method | Path | Who can call it |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | Public |
| POST | `/api/v1/auth/login` | Public |
| GET | `/api/v1/users/me` | Any logged-in user |
| GET | `/api/v1/admin/users` | Role `ADMIN` |
| GET | `/api/v1/ping` | Public |
| GET | `/actuator/health` | Public |
| GET | `/actuator/info` | Public |

Request and response bodies, status codes, and curl examples are in [docs/api/user-service.md](../../docs/api/user-service.md).

## Database

Flyway migration `V1__create_users_table.sql` creates `users` in database `user_db`. Hibernate is set to `ddl-auto: validate`. The `password_hash` column stores a BCrypt hash. See [ADR 0004](../../docs/adr/0004-database-per-service-with-flyway.md) and [ADR 0005](../../docs/adr/0005-stateless-jwt-authentication.md).

## Tests

```text
mvnw.cmd clean verify
```

`PingControllerTest` and `JwtTokenServiceTest` end in `Test`, so Surefire runs them. The ping test loads the web slice and the security filter chain, with the test JWT secret. It does not open a database.

`UserServiceApplicationIT` and `AuthFlowIT` end in `IT`, so Failsafe runs them during `verify`. Both start PostgreSQL in Testcontainers. `AuthFlowIT` walks register, login, `/users/me`, and the admin list.

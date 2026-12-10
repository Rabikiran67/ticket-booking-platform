# user-service API

Base URL when the service runs locally: `http://localhost:8081`.

Successful JSON uses `application/json`. Errors use `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `ProblemDetail`). A validation error adds an `errors` array of `{field, message}`.

The access token is a JWT. Send it as `Authorization: Bearer <accessToken>`. It expires 15 minutes after login unless `JWT_EXPIRY` is set to another duration.

Generate a local secret before starting the service. Spring Boot does not read the `.env` file by itself. Docker Compose does.

```text
openssl rand -base64 48
```

Put that value in `.env` as `JWT_SECRET`. It must be at least 32 bytes. Then set the same variable in the terminal that starts the service.

## POST /api/v1/auth/register

Public. Creates a user with role `USER`. Email is trimmed and stored in lowercase.

Request:

```json
{"email":"ada@example.com","password":"correct-horse","fullName":"Ada Lovelace"}
```

Validation: `email` is required and must be an email, `password` is required and must be 8 to 72 characters, `fullName` is required and must be 2 to 100 characters.

| Status | When |
| --- | --- |
| 201 | User created. Body is `{id, email, fullName, role, createdAt}`. No password. |
| 400 | Validation failed. `errors` lists the fields. |
| 409 | That email is already registered, including a different mix of upper and lower case. |

```text
curl.exe -s -X POST http://localhost:8081/api/v1/auth/register -H "Content-Type: application/json" -d '{"email":"ada@example.com","password":"correct-horse","fullName":"Ada Lovelace"}'
```

## POST /api/v1/auth/login

Public. A wrong password and an unknown email return the same message.

Request:

```json
{"email":"ada@example.com","password":"correct-horse"}
```

| Status | When |
| --- | --- |
| 200 | `{accessToken, tokenType:"Bearer", expiresIn}`. `expiresIn` is seconds. |
| 400 | Email or password is missing, or the email is not a valid email. |
| 401 | `detail` is `Invalid email or password`. |

```text
curl.exe -s -X POST http://localhost:8081/api/v1/auth/login -H "Content-Type: application/json" -d '{"email":"ada@example.com","password":"correct-horse"}'
```

## GET /api/v1/users/me

Any logged-in user. The profile is loaded by the token's `sub` claim (the user id).

| Status | When |
| --- | --- |
| 200 | `{id, email, fullName, role, createdAt}` |
| 401 | Missing or invalid token. `detail` is `Invalid or missing token`. |

```text
curl.exe -s http://localhost:8081/api/v1/users/me -H "Authorization: Bearer <accessToken>"
```

## GET /api/v1/admin/users

Admin only. Query `page` (default 0) and `size` (default 20, maximum 100). Sorted by `createdAt` descending.

| Status | When |
| --- | --- |
| 200 | `{content, page, size, totalElements, totalPages}`. `content` items are profiles, with no password hash. |
| 401 | Missing or invalid token. |
| 403 | The token is valid and the role is not `ADMIN`. |

```text
curl.exe -s "http://localhost:8081/api/v1/admin/users?page=0&size=20" -H "Authorization: Bearer <accessToken>"
```

## GET /api/v1/ping

Public. Unchanged.

```text
curl.exe -s http://localhost:8081/api/v1/ping
```

Response: `{"service":"user-service","status":"UP","timestamp":"..."}`.

## GET /actuator/health

Public. Unchanged. `{"status":"UP"}` when the process is healthy. Spring Boot 4 may also include a `groups` array.

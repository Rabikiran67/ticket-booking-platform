# Authentication

`user-service` issues a short-lived JWT and checks it on later calls. The other services are not in this flow yet. When the API gateway exists, it will validate the same token before it forwards the call. That is described in [ADR 0005](../adr/0005-stateless-jwt-authentication.md).

Passwords are hashed with BCrypt and are never returned. The token's `sub` claim is the user id. `GET /api/v1/users/me` loads that user from PostgreSQL.

```mermaid
sequenceDiagram
  actor Client
  participant API as user-service
  participant DB as PostgreSQL

  Client->>API: POST /api/v1/auth/register
  API->>API: Validate, lowercase email, BCrypt hash
  API->>DB: INSERT into users
  API-->>Client: 201 profile, no password

  Client->>API: POST /api/v1/auth/login
  API->>DB: SELECT user by email
  API->>API: BCrypt check, sign JWT with HS256
  API-->>Client: 200 accessToken

  Client->>API: GET /api/v1/users/me with Authorization Bearer
  API->>API: Check signature, expiry, and issuer
  API->>API: Map roles claim to ROLE_USER or ROLE_ADMIN
  API->>DB: SELECT user by sub
  API-->>Client: 200 profile
```

A call with no token, or with a token whose signature does not match, stops at the security filter. It never reaches the controller. A valid token with role `USER` that calls `/api/v1/admin/users` is authenticated and then rejected with 403.

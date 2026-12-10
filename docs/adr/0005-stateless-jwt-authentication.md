# ADR 0005: Stateless JWT authentication

## Status

Accepted

## Date

2026-12-10

## Context

`user-service` now has to prove who a caller is. Later services (`catalog-service`, `booking-service`, and the rest) will need the same answer, and the API gateway will sit in front of all of them.

The service has no browser session today. Clients are expected to send an `Authorization: Bearer` header. Passwords must never be stored in a form we can turn back into the original password.

Spring Security 7, which ships with Spring Boot 4.1, can issue and check JWTs with `NimbusJwtEncoder` and `NimbusJwtDecoder`. A resource server is the part of the app that receives a token and decides whether the call is allowed. We do not need a second JWT library, and we do not need a filter we wrote ourselves.

## Decision

`user-service` authenticates with a stateless JWT.

- Passwords are hashed with BCrypt before they are saved. The `users` table stores `password_hash` only.
- Login returns an access token signed with HS256. The secret comes from `JWT_SECRET` and must be at least 32 bytes. The service refuses to start if it is shorter. Expiry comes from `JWT_EXPIRY` and defaults to 15 minutes.
- The token claims are `sub` (the user id), `email`, and `roles` (for example `["USER"]`). A `JwtAuthenticationConverter` turns those roles into Spring authorities `ROLE_USER` and `ROLE_ADMIN`.
- The issuer is `ticket-booking/user-service`. The decoder rejects a token with a different issuer, a bad signature, or an expiry in the past.
- Sessions are not created (`SessionCreationPolicy.STATELESS`). CSRF protection is disabled because the browser does not attach this token automatically.
- There is no refresh token in this step. When the access token expires, the client logs in again.

HS256 is a shared-secret signature. It is enough while only `user-service` creates and checks tokens. When the API gateway checks tokens for every service, we will switch to RS256: `user-service` keeps the private key, and the gateway and the other services keep only the public key. That change will be its own ADR, together with refresh tokens.

## Consequences

- A stolen token works until it expires. We cannot revoke one token without a blocklist. Short expiry is the control we have today. Fifteen minutes limits the damage.
- Every service that validates tokens must share the HS256 secret until we move to RS256. Sharing a secret across many services is the reason that move is planned, not optional.
- Login does not tell the client whether the email or the password was wrong. Both failures return the same message, so the endpoint cannot be used to discover which emails are registered.
- `GET /api/v1/users/me` loads the user by the token's `sub`. The email claim is not trusted as the lookup key.
- Adding an admin is a data change (role `ADMIN`). Registration always stores `USER`.

## Alternatives considered

- **A hand-written `OncePerRequestFilter` plus the jjwt library.** It works, and many tutorials still show it. It also means we own parsing, expiry, signature checks, and the security filter order. Spring's resource server already does that, and it stays aligned with security fixes in the framework. We would be reimplementing a solved problem.
- **Server sessions and a cookie.** Simple for a single website. It does not fit a stateless service that other services and a gateway will call, and it forces CSRF protection back on.
- **RS256 from day one.** The right end state for many services. With one service and no gateway yet, a shared secret is less machinery. The token claims stay the same, so the later change is the key type, not the API.
- **Long-lived tokens or refresh tokens now.** More convenient for a client, and more to get wrong (storage, rotation, revocation). Fifteen minutes is enough to prove the flow.

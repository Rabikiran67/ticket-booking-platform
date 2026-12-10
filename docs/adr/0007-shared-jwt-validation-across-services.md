# ADR 0007: Shared JWT validation across services

## Status

Accepted

## Date

2026-12-10

## Context

`catalog-service` has to know whether a caller is an admin. `user-service` already issues the token (ADR 0005): HS256, issuer `ticket-booking/user-service`, and a `roles` claim. There is no API gateway yet, so catalog cannot ask a front door to check the token.

Calling `user-service` on every admin request would couple the two services at runtime. Catalog would fail when user-service is down, and every write would pay for an extra network hop. The token is already signed. A service that knows the secret and the issuer can check it alone.

The security setup is small and is copied into catalog: decoder, issuer check, `roles` mapped to `ROLE_*`, stateless sessions, CSRF off, and `ProblemDetail` for 401 and 403. Catalog does not issue tokens and does not store users.

## Decision

Until the API gateway exists, each service validates the user-service JWT itself with the same `JWT_SECRET` and the same issuer.

- Public catalog reads (`GET` of cities, events, shows, and seat layouts) need no token.
- `/api/v1/admin/**` requires authority `ROLE_ADMIN`.
- A missing or bad token is 401. A valid token with role `USER` is 403.
- The copy is deliberate. We are not extracting a shared library in this step, and we are not changing `user-service`.

The planned replacement is RS256 plus a public-key endpoint (JWKS). `user-service` keeps the private key. The gateway checks the token once and forwards the identity. Services then either trust the gateway or fetch the public key. They will not share the signing secret. That move supersedes this ADR. Refresh tokens and Login with Google stay on the backlog with it.

## Consequences

- The HS256 secret is now on two processes. A leak from either one lets someone mint admin tokens. Both must read it from the environment, never from git.
- The two copies can drift. A claim rename in user-service must be copied here until the gateway is the only checker.
- Catalog never asks user-service "is this token real?". Trust comes from the signature and the issuer. A token minted with the secret and the right issuer is accepted even if that user was deleted, until it expires.
- Changing a user's role does not change tokens already issued. The old token still says `USER` until it expires. The user logs in again to get a token with `ADMIN`.

## Alternatives considered

- A shared Maven module for security. It would remove the copy, and it would make every service release together when the filter changes. Rejected until more than two services need it. ADR 0002 says services do not share code yet.
- Introspect the token by calling user-service. Correct, and a runtime dependency we do not want on the browse path. Rejected.
- RS256 now. Right end state, and more machinery than this step needs before a gateway exists. Recorded as the next step, not this one.

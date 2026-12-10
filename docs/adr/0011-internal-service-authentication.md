# ADR 0011: Internal service authentication with a shared API key

## Status

Accepted

## Date

2026-12-10

## Context

Some routes are not for the customer. `booking-service` calls `POST /internal/payments` and `POST /internal/payments/{id}/refund` on payment-service. Those routes create a charge and move money. A JWT proves which user is logged in. It does not prove that the caller is another one of our services. A customer who can reach port 8084 could create a payment or a refund. Payment results are no longer an HTTP route on booking-service. They arrive on Kafka. See [ADR 0012](0012-kafka-with-transactional-outbox.md).

We do not have an API gateway, a service mesh, or a certificate authority in this repository yet. The services still run as separate processes on one laptop.

## Decision

Internal routes require the header `X-Internal-Api-Key`. The value is `INTERNAL_API_KEY`, the same secret on both services. The filter compares the header to the configured key with a constant-time compare (`MessageDigest.isEqual` after the lengths are handled). A missing or wrong key is 401 `Invalid internal API key` and the controller does not run.

Customer routes stay on the JWT from [ADR 0007](0007-shared-jwt-validation-across-services.md). The webhook is public, because the gateway is not one of our services, and [ADR 0010](0010-payment-saga-with-mock-gateway.md) requires the HMAC signature instead.

This key is a stepping stone for local development and the tests. It is not the design we want in production.

## Consequences

- A customer token cannot create a payment or a refund by calling payment-service's internal routes. Confirming a booking is a Kafka consumer, not an HTTP route a customer can post to.
- Both processes must be started with the same `INTERNAL_API_KEY`. Spring Boot does not read `.env`, so the terminal that starts each service has to export it.
- Anyone who can read the key, or the network between the two processes, can call the internal routes. There is no encryption of that hop and no identity per service. The key is one shared password.
- Rotating the key means restarting every service that checks it. There is no expiry.

## Alternatives considered

- Mutual TLS (mTLS). Each service presents a certificate, and the other side checks it. The caller is a named workload, not a shared password, and the traffic is encrypted. This is what we want once the services run in a cluster. We do not have a certificate setup in this step. Rejected for now.
- OAuth2 client credentials. `payment-service` would ask an authorization server for a short-lived token, with its own client id and secret, and send `Authorization: Bearer` on the internal call. Tokens expire, and each service has its own identity. That needs an authorization server we have not built. Rejected for now.
- A service mesh (Istio, Linkerd). The mesh terminates mTLS beside the process, so the application code does not see certificates. The mesh is infrastructure, not a header we invent. Rejected until the services are deployed that way.
- Leave the internal routes open because they are "not in the public docs". Obscurity is not authentication. The ports are on localhost today and will be on a network later. Rejected.

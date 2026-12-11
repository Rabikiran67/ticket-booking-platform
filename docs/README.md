# SeatSync documentation

Start here when you want the plan behind the code. `user-service`, `catalog-service`, `booking-service`, `payment-service`, and `notification-service` are running. The API gateway is still the plan.

| Document | What it is |
| --- | --- |
| [Architecture overview](architecture/overview.md) | The services, data stores, and the booking flow, in plain English. |
| [Catalog data model](architecture/catalog-data-model.md) | Venues, screens, seats, events, shows, prices, and the indexes. |
| [Booking flow](architecture/booking-flow.md) | Hold, confirm, expiry, and the booking status diagram. |
| [Payment flow](architecture/payment-flow.md) | Checkout, the signed webhook, refunds, and the expiry job. |
| [Events](architecture/events.md) | Kafka topics, keys, and the path from webhook to email. |
| [Authentication](architecture/authentication.md) | Register, login, and calling `/users/me` with a JWT. |
| [user-service API](api/user-service.md) | Endpoints, status codes, and curl examples. |
| [catalog-service API](api/catalog-service.md) | Browse and admin endpoints, with curl examples. |
| [booking-service API](api/booking-service.md) | Holds, confirm, cancel, and availability, with curl examples. |
| [payment-service API](api/payment-service.md) | Internal create, the mock checkout, webhooks, and refunds. |
| [Architecture decision records](adr/README.md) | Important decisions, with the trade-offs written down. |
| [Daily log for 2026-12-10](daily-log/2026-12-10.md) | What was done, learned, and decided. |
| [Diagrams](diagrams/) | Placeholder. Extra diagrams that do not fit in the overview will live here. |

The repository root also has the [README](../README.md), the [contributing guide](../CONTRIBUTING.md), and the [pull request template](../.github/pull_request_template.md).

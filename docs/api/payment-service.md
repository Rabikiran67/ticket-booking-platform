# payment-service API

Base URL when the service runs locally: `http://localhost:8084`.

Successful JSON uses `application/json`. Errors use `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `ProblemDetail`).

Money is integer paise. `amountMinor` of `20000` is ₹200.00. The currency is `INR`. Do not send rupees as a decimal to these endpoints.

PowerShell removes quotes inside a curl string. Write the JSON to a file and send it with `curl.exe --data-binary "@file.json"`.

Three kinds of caller:

- Booking-service, with header `X-Internal-Api-Key`. See [ADR 0011](../adr/0011-internal-service-authentication.md).
- The mock gateway, with header `X-Signature` (HMAC-SHA256 hex of the raw body, secret `PAYMENT_WEBHOOK_SECRET`).
- A logged-in user, with `Authorization: Bearer <accessToken>`, for the one read endpoint.

## POST /internal/payments

Called by booking-service. Header `Idempotency-Key` must equal `bookingId`. Header `X-Internal-Api-Key` is required.

`create-payment.json`:

```json
{"bookingId":"<booking-uuid>","userId":"<user-uuid>","amountMinor":20000,"currency":"INR"}
```

The same booking id again returns the same payment. It does not create a second gateway order.

```json
{"paymentId":"...","gatewayOrderId":"order_...","checkoutUrl":"http://localhost:8084/mock-gateway/orders/order_.../pay","status":"CREATED"}
```

```text
curl.exe -s -X POST http://localhost:8084/internal/payments -H "X-Internal-Api-Key: <internal-key>" -H "Idempotency-Key: <booking-uuid>" -H "Content-Type: application/json" --data-binary "@create-payment.json"
```

A wrong key is 401 `Invalid internal API key`. A key that is not the booking id is 400 `Idempotency-Key must be the booking id`.

## POST /internal/payments/{paymentId}/refund

Idempotent. The first call on a `SUCCEEDED` payment sets `REFUND_PENDING`, stores a refund row, and asks the gateway to send `refund.succeeded`. A second call returns the same refund and does not send another webhook.

```text
curl.exe -s -X POST http://localhost:8084/internal/payments/<payment-id>/refund -H "X-Internal-Api-Key: <internal-key>"
```

A payment that is still `CREATED` is 409 `Payment cannot be refunded`.

## POST /mock-gateway/orders/{gatewayOrderId}/pay

Local checkout. This is not a real Razorpay or Stripe page. Body `{"outcome":"SUCCESS"}` or `{"outcome":"FAILURE"}`. Optional `"duplicate": true` sends the same webhook twice.

The response is 202. The database does not change in this request. About one to two seconds later the mock posts the webhook to this same service.

```text
curl.exe -s -o NUL -w "%{http_code}" -X POST http://localhost:8084/mock-gateway/orders/<gateway-order-id>/pay -H "Content-Type: application/json" --data-binary "@pay.json"
```

## POST /api/v1/payments/webhooks/mock

Public. The signature is required. The hex HMAC is computed over the raw bytes of the body, not over a re-serialized object.

`webhook.json`:

```json
{"eventId":"<unique-id>","type":"payment.succeeded","gatewayOrderId":"order_...","gatewayPaymentId":"pay_...","amountMinor":20000}
```

`type` is `payment.succeeded`, `payment.failed`, or `refund.succeeded`.

A valid new event is 200. The same `eventId` again is 200 and changes nothing. A missing or wrong `X-Signature` is 401 `Invalid webhook signature`.

```text
curl.exe -s -D - -o NUL -X POST http://localhost:8084/api/v1/payments/webhooks/mock -H "Content-Type: application/json" -H "X-Signature: <hex-hmac>" --data-binary "@webhook.json"
```

To see a 401, send `-H "X-Signature: deadbeef"` with any body.

## GET /api/v1/payments/{id}

The user in the token must be the payment's `user_id`. Anyone else gets 404 `Payment not found`. No token is 401.

```text
curl.exe -s http://localhost:8084/api/v1/payments/<payment-id> -H "Authorization: Bearer <token>"
```

```json
{"id":"...","bookingId":"...","status":"SUCCEEDED","amountMinor":20000,"currency":"INR","gatewayOrderId":"order_...","failureReason":null}
```

## Status codes used here

| Code | When |
| --- | --- |
| 200 | Payment created or replayed, webhook accepted, refund accepted, payment read |
| 202 | Mock checkout accepted the outcome |
| 400 | Body or idempotency key is not valid |
| 401 | Bad internal key, bad webhook signature, or missing user token |
| 404 | Unknown payment, or a payment owned by someone else |
| 409 | Refund is not allowed, or the row changed under `@Version` |

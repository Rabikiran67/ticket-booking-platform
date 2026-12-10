# ADR 0014: Signed QR tickets

## Status

Accepted

## Date

2026-12-10

## Context

A ticket has to be something the customer can show at the door and something a forged screenshot cannot invent. The venue scanner may be offline for a moment, and it may also be a laptop that can reach booking-service. We need a check that works on the token itself, and a check that knows whether this booking was already used.

The email and `GET /api/v1/bookings/{id}/ticket.png` must show the same code. Generating a new token on every download would make yesterday's email fail at the gate.

## Decision

When a booking becomes `CONFIRMED`, booking-service builds a ticket token and stores it on the row:

```text
base64url(JSON {bookingId, showId, seats, issuedAt}) + "." + base64url(HMAC-SHA256(payload, TICKET_SIGNING_SECRET))
```

The HMAC covers the base64url payload segment, not a second copy of the JSON. `TICKET_SIGNING_SECRET` is at least 32 bytes. The comparison uses `MessageDigest.isEqual`.

`GET /api/v1/bookings/{id}/ticket.png` is the owner only, and only when the booking is `CONFIRMED`. The PNG is a QR code of the stored token (ZXing).

`POST /api/v1/tickets/check-in` takes `{ticketToken}`. It stands in for venue staff and requires `ADMIN`. The handler checks the signature, loads the booking, requires `CONFIRMED`, requires the show's calendar day in Asia/Kolkata to be today, and sets `checked_in_at`. A second scan is 409 `already used`. A bad signature is 400 `Ticket signature is not valid`.

The same stored token is placed on `BookingConfirmed`, so the email QR and the download are the same bytes.

## Consequences

- A scanner can reject a token whose payload was edited, without trusting the client that rendered the QR code.
- A valid signature is not enough to enter. The booking might have been cancelled after the token was issued, or the token might already have been scanned. The gate reads `booking_db`.
- Anyone who learns `TICKET_SIGNING_SECRET` can mint tokens. The secret is not a JWT secret and is not committed. Rotating it invalidates every ticket already emailed.
- Check-in "today" follows the show's instant in Asia/Kolkata, not the server's default zone. The JVM itself stays on UTC.

## Alternatives considered

- An unsigned QR that is only the booking id. Trivial to forge by typing a UUID into a QR generator. The database would still reject an unknown id, but a guessed or leaked id would look real to a scanner that only displays the payload. Rejected.
- Trust the signature and skip the database. Offline entry becomes possible, and so does reuse: a photo of a valid QR would scan all evening, and a cancelled booking would still verify. Rejected.
- A short random code stored in the database, with no signature. The database is then the only check, which we still want, but a copied code cannot be spotted before the lookup, and the token carries no seat list the scanner can show while the network is slow. The signature is cheap. We kept both.

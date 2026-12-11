# ADR 0008: Seat holds with Redis Lua and a database unique index

## Status

Accepted

## Date

2026-12-10

## Context

Two customers can click the same seat in the same millisecond. A check that reads "is this seat free?" and then writes the booking is a check-then-act race: both reads can pass before either write lands. Catalog already hit the same shape when two admins create overlapping shows. The friendly count is still there, and `shows_no_scheduled_overlap` is the backstop. Booking needs the same honesty for seats, under a much larger crowd.

A hold is temporary. The customer has about 10 minutes (`HOLD_TTL`, default `PT10M`) to confirm. After that the seat must be free again without a cleanup job. Confirm inserts `PENDING_PAYMENT`. The payment saga in [ADR 0010](0010-payment-saga-with-mock-gateway.md) moves that row to `CONFIRMED`, `CANCELLED`, or `EXPIRED`. A confirmed booking stays until the owner cancels, and a cancel must put the seat back on sale.

The seat layout lives in `catalog_db`. Bookings live in `booking_db`. There is no foreign key across those databases.

## Decision

Hold seats in Redis, and refuse a second active booking in PostgreSQL.

- `POST /api/v1/shows/{showId}/holds` runs one Lua script. The script either sets every `hold:{showId}:{seatId}` key to the new hold id with the TTL, or it sets nothing and returns the keys that were already taken. Redis runs Lua on its single thread, so no other command interleaves mid-script.
- The same script stores `holdinfo:{holdId}` (user, show, seats, prices, total, expiry) and `userhold:{userId}:{showId}`. One user has one active hold per show. A new hold replaces the old one inside the same script, and a seat key is deleted only when its value is still the old hold id.
- A seat that already has a `booking_seats` row with `released_at IS NULL` cannot be held. That check happens before the script.
- `DELETE /api/v1/holds/{holdId}` runs a second script. It deletes a seat key only when `GET` still equals this hold id. A plain `DEL` is wrong: the hold can expire, another customer can take the seat, and `DEL` would remove the new owner's key.
- Confirm inserts `bookings` and `booking_seats` in one transaction, then runs the safe release. The partial unique index `uq_booking_seat_active` on `(show_id, seat_id) WHERE released_at IS NULL` is the last line. Cancel sets `released_at`, so the row leaves the index and the seat can be sold again.
- Confirm requires `Idempotency-Key`. `UNIQUE (user_id, idempotency_key)` returns the same booking when the same key is sent again.

## Consequences

- Redis is the fast path that stops a stampede from all reaching PostgreSQL. The unique index still blocks a double sale if Redis loses data, a hold expires in the gap between the check and the insert, or two confirms race.
- If Redis crashes, every hold disappears. Confirm of a missing hold is 410. Seats look available. The index still refuses a second active row for a seat that was already booked. Held-but-not-confirmed seats are simply free again, which is the safe direction.
- If the database insert commits and the Redis release fails, the keys live until the TTL. Availability treats a booked seat as `BOOKED` even when a hold key remains, because the database result wins.
- The hold TTL is the cleanup. There is no sweeper. A clock skew between app servers does not matter: Redis expires the key.
- Lua scripts must stay short. A script that called catalog or PostgreSQL would block every other Redis command.

## Alternatives considered

- `SELECT ... FOR UPDATE` on a seat row (pessimistic lock). One transaction locks the row, others wait, and the database is correct. We do not have a seat-inventory row in `booking_db` for every chair of every show, and a popular show would queue thousands of transactions on the same rows. The lock is also held for the whole checkout if we lock at "pick seats" and keep the transaction open until pay. We will not hold a database transaction open for 10 minutes. Rejected as the primary hold mechanism. The unique index is the pessimistic fact at insert time, without a long lock.
- Optimistic locking (`@Version`) on a seat row. Each hold reads the version and updates `WHERE version = ?`. A conflict retries. That works for a row that already exists and is updated rarely (we use `@Version` on `bookings` for cancel). Creating the first hold still needs a row to version, and a thousand retries on one seat is a stampede against PostgreSQL. Rejected for the hold itself.
- A Redisson distributed lock around the check and the insert. The lock is correct only when every writer takes it, and the critical section still does a network round trip to PostgreSQL while holding Redis. A crash while the lock is held waits for the lock TTL. Our Lua script is the critical section: it does not lock and then do other work. The script is the work. Rejected.
- A queue: every hold request is a message, and one consumer per show decides the winner. That serializes correctly and is how we would absorb a million clicks later (see the booking README and the interview notes in the daily log). It adds Kafka, which this step is not allowed to add, and it makes "hold these seats" asynchronous. The customer would poll for a result. Rejected for now. The queue is the scale-out path, not the first design.

## Scaling note

One Redis runs the script on a single thread, so every key the script touches is on that process. Redis Cluster splits keys across nodes by hash slot. A Lua script is rejected when its keys are not all in the same slot. If a key contains `{...}`, only the text inside the braces is hashed. That is a hash tag. The keys this script uses would be rewritten so they share the show id, for example `hold:{<showId>}:<seatId>`, `holdinfo:{<showId>}:<holdId>`, and `userhold:{<showId>}:<userId>`. Every seat of one show then lives on one node.

Those keys have to be passed in `KEYS`, not hidden in `ARGV`. Cluster reads `KEYS` to choose the node. A key that appears only in `ARGV` is invisible to the router, and the script can run on a node that does not own it. The script already receives its keys through `KEYS`. The key names do not use hash tags yet, because this project runs one Redis. No code change in this step.

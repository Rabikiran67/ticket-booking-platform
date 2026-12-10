# ADR 0006: Redis cache-aside for the catalog

## Status

Accepted

## Date

2026-12-10

## Context

Browse traffic reads the same event, show, and city list over and over. Those rows change only when an admin edits them. Hitting PostgreSQL for every page view is wasted work, and it will get worse when a show goes on sale.

Seat holds are a different Redis job. They belong to `booking-service` and are not part of this step. This decision is only about caching catalog reads.

Spring Cache can sit in front of a method. The first call runs the method and stores the return value. The next call with the same key returns the stored value and does not run the method. That pattern is cache-aside: the application checks the cache, and on a miss it reads the database and fills the cache.

## Decision

`catalog-service` caches browse reads in Redis with Spring Cache.

- Cached values are DTO records, not JPA entities. An entity in the cache would keep a persistence session and lazy fields that do not exist on the next request.
- Cache names and TTLs: `event` 10 minutes, `show` 10 minutes, `showSeats` 1 hour, `cities` 1 hour. Keys are prefixed `catalog::`, so a cached event looks like `catalog::event::<id>`.
- Values are JSON, written by Jackson (`GenericJacksonJsonRedisSerializer`). Java serialization is not used. It is not safe to read from another process, and it ties the bytes to one class version.
- Records are final. The serializer's built-in typing skips final classes, so a cache hit came back as a map. Typing is set to `NON_FINAL_AND_RECORDS`, and the JSON carries an `@class` hint so the hit becomes the same record again. The allowed types are this service's packages and `java.*`.
- The paged search `GET /api/v1/events` is not cached. City, category, date, query text, page, and size multiply into a huge key space, and most of those keys are requested once.
- Admin writes evict or replace the entries they change. Updating an event evicts `event::<id>` and the shows of that event, because a show DTO copies the event title. Cancelling a show evicts `show::<id>` and `showSeats::<id>`. Creating a venue clears `cities`.
- If Redis throws, a `CacheErrorHandler` logs the error and does not rethrow. The request continues and reads PostgreSQL. This is fail-open: a dead cache makes pages slower, it does not make browse fail.

## Consequences

- A cached page can be stale until the TTL or until an admin write evicts it. Ten minutes is acceptable for a title or a price that an admin just changed. It would not be acceptable for "is this seat still free?", which is why seat availability is not cached here and will be owned by `booking-service`.
- Eviction has to be listed on every write that changes a cached value. A new admin endpoint that forgets `@CacheEvict` serves the old DTO until the TTL.
- `@Cacheable` works through a Spring proxy. A method in the same class that calls `this.get(...)` skips the cache. Show writes call the load method on the injected bean so a cancel does not return the cached copy.
- Fail-open does not hide a Redis that refuses the connection at startup. It covers cache get, put, and evict errors after the client exists. A stopped Redis during a request is logged, and the database answers.

## Alternatives considered

- No cache. Simple, and too slow once browse traffic is real. Rejected for the hot pages. Search stays uncached for the reason above.
- Write-through: every admin write updates Redis in the same step as PostgreSQL. We evict instead. The next read fills the cache from the database, so there is one writer of the cached shape (the query) and no second copy of the mapping in the write path.
- Cache the Spring Data `Page` from search. The key space is the problem, not the serializer. Rejected.
- Java serialization (`JdkSerializationRedisSerializer`). The bytes are not readable, not portable, and have a history of unsafe deserialization. Rejected.

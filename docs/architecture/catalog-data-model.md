# Catalog data model

`catalog-service` owns this schema in database `catalog_db`. Flyway file `V1__create_catalog_schema.sql` creates it. Hibernate is set to `ddl-auto: validate`, so it checks the entities and does not change the tables.

Seat availability is not in this model. A seat row here is a place in the room. Whether that place is free for a show is `booking-service`'s job.

## Diagram

```mermaid
erDiagram
    venues ||--o{ screens : has
    screens ||--o{ seats : has
    screens ||--o{ shows : hosts
    events ||--o{ shows : scheduled_as
    shows ||--o{ show_prices : priced_by

    venues {
        uuid id PK
        string name
        string city
        string address
        timestamptz created_at
    }
    screens {
        uuid id PK
        uuid venue_id FK
        string name
    }
    seats {
        uuid id PK
        uuid screen_id FK
        string row_label
        int seat_number
        string seat_type
    }
    events {
        uuid id PK
        string title
        string description
        string category
        string language
        int duration_minutes
        string age_rating
        date release_date
        string poster_url
        timestamptz created_at
        timestamptz updated_at
    }
    shows {
        uuid id PK
        uuid event_id FK
        uuid screen_id FK
        timestamptz start_time
        timestamptz end_time
        string status
    }
    show_prices {
        uuid show_id PK_FK
        string seat_type PK
        numeric price
    }
```

## Tables

- `venues` — a building. `city` is plain text. `GET /api/v1/cities` is the distinct cities that have at least one venue.
- `screens` — a room inside a venue. Unique on `(venue_id, name)`.
- `seats` — one chair. Unique on `(screen_id, row_label, seat_number)`. `seat_type` is `REGULAR`, `PREMIUM`, or `RECLINER`.
- `events` — a movie or a live event. `category` is `MOVIE`, `CONCERT`, `COMEDY`, `SPORTS`, or `THEATRE`.
- `shows` — one screening or performance. `status` is `SCHEDULED` or `CANCELLED`. `end_time` must be after `start_time`. A new show must not overlap another `SCHEDULED` show on the same screen. The Java count is a friendly check. `V2__prevent_overlapping_shows.sql` is the backstop: exclusion constraint `shows_no_scheduled_overlap` on the same `screen_id` and an overlapping `tstzrange(start_time, end_time, '[)')`, only while `status = 'SCHEDULED'`. A show that ends when the next one starts is allowed. A cancelled show leaves the predicate and stops blocking the screen. Two admins who both pass the count still hit the constraint, and the API returns 409.
- `show_prices` — the price of one seat type at one show. Primary key is `(show_id, seat_type)`. `price` is `NUMERIC(10,2)`.

## Indexes

| Index | Columns | Query it serves |
| --- | --- | --- |
| `idx_venues_city` | `venues(city)` | Cities list, and "venues in this city" when grouping shows. |
| `idx_events_category` | `events(category)` | Search filtered by category. |
| `idx_shows_event_start` | `shows(event_id, start_time)` | Shows for one event from a start time forward. |
| `idx_shows_screen_start` | `shows(screen_id, start_time)` | Overlap check: other scheduled shows on this screen in a time window. |
| `shows_no_scheduled_overlap` | GiST on `screen_id` and `tstzrange(start_time, end_time, '[)')` where `status = 'SCHEDULED'` | Refuses a second scheduled show on that screen for an overlapping time. Needs the `btree_gist` extension. |

An index is a sorted side structure. PostgreSQL can jump to the matching rows instead of reading the whole table. It costs space and makes writes a little slower. These four match the filters we actually run. Check one with `EXPLAIN ANALYZE` before adding more.

## Money and time

`price` is `NUMERIC(10,2)` in SQL and `BigDecimal` in Java. `double` is binary floating point. `0.10` is not exact in binary, and money bugs show up as a rupee off after many adds. `BigDecimal` keeps the decimal we wrote.

`start_time` and `end_time` are `TIMESTAMPTZ`. PostgreSQL stores the instant in UTC and you can send any offset. A show at 18:00 in India and a show at 18:00 in UTC are different instants. `timestamp` without time zone would drop that fact. The JVM runs in UTC so the driver does not apply `Asia/Calcutta`.

CREATE TABLE venues (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    city VARCHAR(80) NOT NULL,
    address VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- City browse and "events in this city" both filter venues by city.
CREATE INDEX idx_venues_city ON venues (city);

CREATE TABLE screens (
    id UUID PRIMARY KEY,
    venue_id UUID NOT NULL REFERENCES venues (id),
    name VARCHAR(80) NOT NULL,
    UNIQUE (venue_id, name)
);

CREATE TABLE seats (
    id UUID PRIMARY KEY,
    screen_id UUID NOT NULL REFERENCES screens (id),
    row_label VARCHAR(4) NOT NULL,
    seat_number INTEGER NOT NULL,
    seat_type VARCHAR(20) NOT NULL CHECK (seat_type IN ('REGULAR', 'PREMIUM', 'RECLINER')),
    UNIQUE (screen_id, row_label, seat_number)
);

CREATE TABLE events (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    category VARCHAR(20) NOT NULL CHECK (category IN ('MOVIE', 'CONCERT', 'COMEDY', 'SPORTS', 'THEATRE')),
    language VARCHAR(40) NOT NULL,
    duration_minutes INTEGER NOT NULL,
    age_rating VARCHAR(10) NOT NULL,
    release_date DATE,
    poster_url VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Search filters events by category on its own, before it looks at shows.
CREATE INDEX idx_events_category ON events (category);

CREATE TABLE shows (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL REFERENCES events (id),
    screen_id UUID NOT NULL REFERENCES screens (id),
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SCHEDULED', 'CANCELLED')),
    CHECK (end_time > start_time)
);

-- "Shows for this event, soonest first" reads event_id then start_time.
CREATE INDEX idx_shows_event_start ON shows (event_id, start_time);

-- Overlap checks and a screen's timetable read screen_id then start_time.
CREATE INDEX idx_shows_screen_start ON shows (screen_id, start_time);

CREATE TABLE show_prices (
    show_id UUID NOT NULL REFERENCES shows (id),
    seat_type VARCHAR(20) NOT NULL CHECK (seat_type IN ('REGULAR', 'PREMIUM', 'RECLINER')),
    price NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    PRIMARY KEY (show_id, seat_type)
);

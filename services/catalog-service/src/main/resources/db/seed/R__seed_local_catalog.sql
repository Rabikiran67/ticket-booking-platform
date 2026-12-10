-- Local demo data only. Loaded when the local profile adds classpath:db/seed.
-- This is a repeatable migration (R__), not V2. A later real migration can be V2
-- without sharing a version number with the seed.
-- Fixed ids and ON CONFLICT DO NOTHING make a second run insert nothing new.
-- Show times are computed from now(), so a fresh database always gets the next 7 days.
-- A re-run does not move existing rows. Drop catalog_db locally to refresh them.

INSERT INTO venues (id, name, city, address) VALUES
    ('11111111-1111-1111-1111-111111111111', 'PVR Forum Mall', 'Bengaluru', 'Hosur Road, Koramangala'),
    ('11111111-1111-1111-1111-111111111112', 'INOX Garuda', 'Bengaluru', 'Magrath Road, Ashok Nagar'),
    ('22222222-2222-2222-2222-222222222221', 'PVR Inorbit', 'Hyderabad', 'HITEC City'),
    ('22222222-2222-2222-2222-222222222222', 'AMB Cinemas', 'Hyderabad', 'Gachibowli'),
    ('33333333-3333-3333-3333-333333333331', 'PVR Phoenix', 'Mumbai', 'High Street Phoenix, Lower Parel'),
    ('33333333-3333-3333-3333-333333333332', 'INOX Nariman', 'Mumbai', 'Nariman Point')
ON CONFLICT (id) DO NOTHING;

INSERT INTO screens (id, venue_id, name) VALUES
    ('11111111-1111-1111-1111-111111110011', '11111111-1111-1111-1111-111111111111', 'Screen 1'),
    ('11111111-1111-1111-1111-111111110012', '11111111-1111-1111-1111-111111111111', 'Screen 2'),
    ('11111111-1111-1111-1111-111111110021', '11111111-1111-1111-1111-111111111112', 'Screen 1'),
    ('11111111-1111-1111-1111-111111110022', '11111111-1111-1111-1111-111111111112', 'Screen 2'),
    ('22222222-2222-2222-2222-222222220011', '22222222-2222-2222-2222-222222222221', 'Screen 1'),
    ('22222222-2222-2222-2222-222222220012', '22222222-2222-2222-2222-222222222221', 'Screen 2'),
    ('22222222-2222-2222-2222-222222220021', '22222222-2222-2222-2222-222222222222', 'Screen 1'),
    ('22222222-2222-2222-2222-222222220022', '22222222-2222-2222-2222-222222222222', 'Screen 2'),
    ('33333333-3333-3333-3333-333333330011', '33333333-3333-3333-3333-333333333331', 'Screen 1'),
    ('33333333-3333-3333-3333-333333330012', '33333333-3333-3333-3333-333333333331', 'Screen 2'),
    ('33333333-3333-3333-3333-333333330021', '33333333-3333-3333-3333-333333333332', 'Screen 1'),
    ('33333333-3333-3333-3333-333333330022', '33333333-3333-3333-3333-333333333332', 'Screen 2')
ON CONFLICT (venue_id, name) DO NOTHING;

-- 8 rows x 12 seats. Rows A-B regular, C-F premium, G-H recliner.
-- The uuid is derived from the screen, row, and seat number, so it stays the same on every run.
INSERT INTO seats (id, screen_id, row_label, seat_number, seat_type)
SELECT (
           substr(h, 1, 8) || '-' || substr(h, 9, 4) || '-' ||
           '4' || substr(h, 14, 3) || '-' ||
           '8' || substr(h, 18, 3) || '-' ||
           substr(h, 21, 12)
       )::uuid,
       sc.id,
       chr(64 + r.n),
       seat.n,
       CASE
           WHEN r.n >= 7 THEN 'RECLINER'
           WHEN r.n >= 3 THEN 'PREMIUM'
           ELSE 'REGULAR'
       END
FROM screens sc
CROSS JOIN generate_series(1, 8) AS r(n)
CROSS JOIN generate_series(1, 12) AS seat(n)
CROSS JOIN LATERAL (
    SELECT md5(sc.id::text || ':' || r.n::text || ':' || seat.n::text) AS h
) AS hash
ON CONFLICT (screen_id, row_label, seat_number) DO NOTHING;

INSERT INTO events (id, title, description, category, language, duration_minutes, age_rating, release_date, poster_url) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1', 'The Last Screening', 'A projectionist stays for one more show.', 'MOVIE', 'English', 148, 'UA', DATE '2026-11-20', 'https://example.com/posters/last-screening.jpg'),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2', 'Monsoon Express', 'Two strangers share a train through the rains.', 'MOVIE', 'Hindi', 136, 'U', DATE '2026-12-01', 'https://example.com/posters/monsoon-express.jpg'),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3', 'City Lights Live', 'An outdoor set with the city skyline behind the stage.', 'CONCERT', 'Instrumental', 120, 'U', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4', 'Open Mic Night', 'Eight comedians, one microphone, no script.', 'COMEDY', 'English', 90, 'A', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa5', 'Derby Night', 'The season match, shown on the big screen.', 'SPORTS', 'English', 180, 'U', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa6', 'The Quiet Room', 'A two-actor play about a family argument.', 'THEATRE', 'English', 110, 'UA', NULL, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO shows (id, event_id, screen_id, start_time, end_time, status)
SELECT (
           substr(h, 1, 8) || '-' || substr(h, 9, 4) || '-' ||
           '4' || substr(h, 14, 3) || '-' ||
           '8' || substr(h, 18, 3) || '-' ||
           substr(h, 21, 12)
       )::uuid,
       e.id,
       sc.id,
       date_trunc('day', now()) + (day.n || ' days')::interval + interval '18 hours',
       date_trunc('day', now()) + (day.n || ' days')::interval + interval '21 hours',
       'SCHEDULED'
FROM events e
JOIN venues v ON v.name = CASE e.title
    WHEN 'The Last Screening' THEN 'PVR Forum Mall'
    WHEN 'Monsoon Express' THEN 'INOX Garuda'
    WHEN 'City Lights Live' THEN 'PVR Inorbit'
    WHEN 'Open Mic Night' THEN 'AMB Cinemas'
    WHEN 'Derby Night' THEN 'PVR Phoenix'
    WHEN 'The Quiet Room' THEN 'INOX Nariman'
END
JOIN screens sc ON sc.venue_id = v.id AND sc.name = 'Screen 1'
CROSS JOIN generate_series(0, 6) AS day(n)
CROSS JOIN LATERAL (
    SELECT md5(e.id::text || ':day:' || day.n::text) AS h
) AS hash
ON CONFLICT (id) DO NOTHING;

INSERT INTO show_prices (show_id, seat_type, price)
SELECT s.id, price.seat_type, price.amount
FROM shows s
CROSS JOIN (VALUES
    ('REGULAR', 200.00),
    ('PREMIUM', 350.00),
    ('RECLINER', 500.00)
) AS price(seat_type, amount)
ON CONFLICT (show_id, seat_type) DO NOTHING;

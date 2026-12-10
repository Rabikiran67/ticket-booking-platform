-- Local demo data only. Flyway loads this file when the local profile is active.
-- Show times use now(), so a restart next week still has upcoming shows.

INSERT INTO venues (id, name, city, address) VALUES
    ('11111111-1111-1111-1111-111111111111', 'PVR Forum Mall', 'Bengaluru', 'Hosur Road, Koramangala'),
    ('11111111-1111-1111-1111-111111111112', 'INOX Garuda', 'Bengaluru', 'Magrath Road, Ashok Nagar'),
    ('22222222-2222-2222-2222-222222222221', 'PVR Inorbit', 'Hyderabad', 'HITEC City'),
    ('22222222-2222-2222-2222-222222222222', 'AMB Cinemas', 'Hyderabad', 'Gachibowli'),
    ('33333333-3333-3333-3333-333333333331', 'PVR Phoenix', 'Mumbai', 'High Street Phoenix, Lower Parel'),
    ('33333333-3333-3333-3333-333333333332', 'INOX Nariman', 'Mumbai', 'Nariman Point');

INSERT INTO screens (id, venue_id, name)
SELECT gen_random_uuid(), v.id, s.name
FROM venues v
CROSS JOIN (VALUES ('Screen 1'), ('Screen 2')) AS s(name);

-- 8 rows x 12 seats. Rows A-B regular, C-F premium, G-H recliner.
INSERT INTO seats (id, screen_id, row_label, seat_number, seat_type)
SELECT gen_random_uuid(),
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
CROSS JOIN generate_series(1, 12) AS seat(n);

INSERT INTO events (id, title, description, category, language, duration_minutes, age_rating, release_date, poster_url) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1', 'The Last Screening', 'A projectionist stays for one more show.', 'MOVIE', 'English', 148, 'UA', DATE '2026-11-20', 'https://example.com/posters/last-screening.jpg'),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2', 'Monsoon Express', 'Two strangers share a train through the rains.', 'MOVIE', 'Hindi', 136, 'U', DATE '2026-12-01', 'https://example.com/posters/monsoon-express.jpg'),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3', 'City Lights Live', 'An outdoor set with the city skyline behind the stage.', 'CONCERT', 'Instrumental', 120, 'U', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa4', 'Open Mic Night', 'Eight comedians, one microphone, no script.', 'COMEDY', 'English', 90, 'A', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa5', 'Derby Night', 'The season match, shown on the big screen.', 'SPORTS', 'English', 180, 'U', NULL, NULL),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa6', 'The Quiet Room', 'A two-actor play about a family argument.', 'THEATRE', 'English', 110, 'UA', NULL, NULL);

INSERT INTO shows (id, event_id, screen_id, start_time, end_time, status)
SELECT gen_random_uuid(),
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
CROSS JOIN generate_series(0, 6) AS day(n);

INSERT INTO show_prices (show_id, seat_type, price)
SELECT s.id, price.seat_type, price.amount
FROM shows s
CROSS JOIN (VALUES
    ('REGULAR', 200.00),
    ('PREMIUM', 350.00),
    ('RECLINER', 500.00)
) AS price(seat_type, amount);

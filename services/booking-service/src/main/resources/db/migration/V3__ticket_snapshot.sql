-- Snapshot of the show and the buyer, taken when the booking is created.
-- The ticket email and the QR code read these columns. They do not call catalog or user-service.

ALTER TABLE bookings
    ADD COLUMN user_email VARCHAR(255),
    ADD COLUMN event_title VARCHAR(200),
    ADD COLUMN venue_name VARCHAR(200),
    ADD COLUMN screen_name VARCHAR(200),
    ADD COLUMN show_start_time TIMESTAMPTZ,
    ADD COLUMN ticket_token TEXT,
    ADD COLUMN checked_in_at TIMESTAMPTZ;

UPDATE bookings
SET user_email = 'unknown@example.com',
    event_title = 'Unknown event',
    venue_name = 'Unknown venue',
    screen_name = 'Unknown screen',
    show_start_time = created_at
WHERE user_email IS NULL;

ALTER TABLE bookings
    ALTER COLUMN user_email SET NOT NULL,
    ALTER COLUMN event_title SET NOT NULL,
    ALTER COLUMN venue_name SET NOT NULL,
    ALTER COLUMN screen_name SET NOT NULL,
    ALTER COLUMN show_start_time SET NOT NULL;

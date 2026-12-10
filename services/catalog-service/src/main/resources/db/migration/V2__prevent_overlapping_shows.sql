-- The Java overlap check reads, then inserts. Two admins can both pass the read
-- before either insert lands. This constraint is the database backstop.
-- btree_gist lets one GiST index compare UUIDs with "=" and time ranges with "&&".
-- The range is half-open, so a show that ends at 18:00 does not block one that starts at 18:00.
-- Cancelled shows drop out of the predicate and stop blocking the screen.

CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE shows
    ADD CONSTRAINT shows_no_scheduled_overlap
    EXCLUDE USING gist (
        screen_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    )
    WHERE (status = 'SCHEDULED');

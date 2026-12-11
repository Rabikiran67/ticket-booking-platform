-- Language is an equality filter on the event row, separate from the show-time filters.
CREATE INDEX idx_events_language ON events (language);

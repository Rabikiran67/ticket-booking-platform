-- Creates notification-service's database on a brand-new Postgres volume.
-- Postgres runs files in docker-entrypoint-initdb.d only during the first initialization.
-- An existing volume ignores this file. Create the database by hand in that case:
--   docker exec tb-postgres psql -U postgres -c "CREATE DATABASE notification_db"
SELECT 'CREATE DATABASE notification_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'notification_db')\gexec

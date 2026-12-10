-- Creates catalog-service's database on a brand-new Postgres volume.
-- Postgres runs files in docker-entrypoint-initdb.d only during the first initialization.
-- An existing volume ignores this file. Create the database by hand in that case:
--   docker exec tb-postgres psql -U postgres -c "CREATE DATABASE catalog_db"
SELECT 'CREATE DATABASE catalog_db'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'catalog_db')\gexec

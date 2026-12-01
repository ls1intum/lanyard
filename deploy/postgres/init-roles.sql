SELECT rtrim(pg_read_file('/run/secrets/db-password'), E'\r\n') AS runtime_password \gset
SELECT rtrim(pg_read_file('/run/secrets/db-migration-password'), E'\r\n') AS migration_password \gset

BEGIN;
SELECT 'CREATE ROLE lanyard_runtime LOGIN' WHERE NOT EXISTS
    (SELECT FROM pg_roles WHERE rolname = 'lanyard_runtime') \gexec
SELECT 'CREATE ROLE lanyard_migrator LOGIN' WHERE NOT EXISTS
    (SELECT FROM pg_roles WHERE rolname = 'lanyard_migrator') \gexec
ALTER ROLE lanyard_runtime PASSWORD :'runtime_password';
ALTER ROLE lanyard_migrator PASSWORD :'migration_password';
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO lanyard_migrator;
GRANT USAGE ON SCHEMA public TO lanyard_runtime;

-- Transfer the application's tables when upgrading a dedicated Lanyard database.
SELECT format('ALTER TABLE public.%I OWNER TO lanyard_migrator', tablename)
    FROM pg_tables WHERE schemaname = 'public' \gexec
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO lanyard_runtime;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO lanyard_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE lanyard_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO lanyard_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE lanyard_migrator IN SCHEMA public
    GRANT USAGE ON SEQUENCES TO lanyard_runtime;
SELECT 'REVOKE ALL ON public.flyway_schema_history FROM lanyard_runtime'
    WHERE to_regclass('public.flyway_schema_history') IS NOT NULL \gexec
SELECT 'REVOKE UPDATE, DELETE, TRUNCATE ON public.audit_event FROM lanyard_runtime'
    WHERE to_regclass('public.audit_event') IS NOT NULL \gexec
SELECT 'REVOKE UPDATE, DELETE, TRUNCATE ON public.server_start FROM lanyard_runtime'
    WHERE to_regclass('public.server_start') IS NOT NULL \gexec
COMMIT;

-- One row per start of the application server, with the commit it was built from.
CREATE TABLE server_start (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    started_at timestamptz NOT NULL,
    commit_hash text NOT NULL CHECK (commit_hash <> '')
);

-- Append-only, like the audit log.
DO $$
BEGIN
    IF EXISTS (SELECT FROM pg_roles WHERE rolname = 'lanyard_runtime') THEN
        REVOKE UPDATE, DELETE, TRUNCATE ON public.server_start FROM lanyard_runtime;
    END IF;
END;
$$;

DO $$
BEGIN
    IF EXISTS (SELECT FROM pg_roles WHERE rolname = 'lanyard_runtime') THEN
        REVOKE ALL ON public.flyway_schema_history FROM lanyard_runtime;
        REVOKE UPDATE, DELETE, TRUNCATE ON public.audit_event FROM lanyard_runtime;
    END IF;
END;
$$;

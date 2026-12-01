CREATE TABLE audit_event (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    actor_type text NOT NULL CHECK (actor_type IN ('SYSTEM', 'USER')),
    actor_id uuid,
    affected_user_id uuid,
    action text NOT NULL,
    organization_id uuid,
    project_id uuid,
    subject text,
    old_value text,
    new_value text,
    details text
);

CREATE TABLE job_run (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    started_at timestamptz NOT NULL,
    finished_at timestamptz,
    succeeded boolean
);
CREATE TABLE github_installation (
    id bigint PRIMARY KEY,
    github_org_id bigint NOT NULL,
    login text,
    paused boolean NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX github_active_installation ON github_installation(github_org_id) WHERE NOT paused;
CREATE TABLE provisioning_task (
    id uuid PRIMARY KEY,
    position bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    type text NOT NULL,
    dedupe_key text NOT NULL,
    lane text NOT NULL,
    membership_id uuid,
    project_id uuid,
    payload jsonb NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING','DONE','FAILED')),
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL,
    last_error text,
    failure_kind text,
    outcome text,
    outcome_details jsonb,
    outcome_at timestamptz,
    outcome_applied_at timestamptz,
    last_requeued_at timestamptz,
    last_reported_at timestamptz
);
CREATE UNIQUE INDEX provisioning_open_key ON provisioning_task(dedupe_key) WHERE status IN ('PENDING','FAILED');
CREATE INDEX provisioning_pending_lane ON provisioning_task(lane, position) WHERE status = 'PENDING';
CREATE INDEX provisioning_due ON provisioning_task(next_attempt_at, position) WHERE status = 'PENDING';
CREATE INDEX provisioning_membership ON provisioning_task(membership_id, position);
CREATE TABLE github_delivery (
    id text PRIMARY KEY,
    received_at timestamptz NOT NULL,
    event text NOT NULL,
    body jsonb NOT NULL,
    processed_at timestamptz
);

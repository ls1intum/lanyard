CREATE TABLE access_grant (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    project_id uuid NOT NULL,
    origin text NOT NULL CHECK (origin IN ('REQUESTED','ASSIGNED')),
    kind text NOT NULL CHECK (kind IN ('NEW','RENEW')),
    status text NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    requested_at timestamptz NOT NULL,
    decided_at timestamptz,
    decided_by uuid,
    rejection_comment text,
    duration text,
    ends_at timestamptz
);
CREATE UNIQUE INDEX one_pending_request ON access_grant (project_id, user_id)
    WHERE status = 'PENDING' AND origin = 'REQUESTED';
CREATE TABLE membership (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL,
    organization_id uuid NOT NULL,
    project_id uuid NOT NULL,
    role text NOT NULL CHECK (role IN ('DEVELOPER','MAINTAINER')),
    status text NOT NULL CHECK (status IN ('PROVISIONING','ACTIVE','ENDED')),
    grant_id uuid NOT NULL REFERENCES access_grant(id),
    starts_at timestamptz,
    ends_at timestamptz,
    ended_at timestamptz,
    end_reason text
);
CREATE UNIQUE INDEX one_open_membership ON membership (project_id, user_id, role) WHERE status <> 'ENDED';
CREATE INDEX membership_organization_user ON membership (organization_id, user_id) WHERE status <> 'ENDED';
CREATE INDEX membership_expiry ON membership (ends_at, id) WHERE status <> 'ENDED';

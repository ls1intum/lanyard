CREATE TABLE conduct_copy (
    singleton boolean PRIMARY KEY DEFAULT true CHECK (singleton),
    html text,
    source_url text NOT NULL,
    sha256 text,
    fetched_at timestamptz,
    last_error text
);
CREATE TABLE conduct_acceptance (
    grant_id uuid PRIMARY KEY REFERENCES access_grant(id),
    accepted_at timestamptz NOT NULL,
    source_url text NOT NULL,
    sha256 text NOT NULL
);

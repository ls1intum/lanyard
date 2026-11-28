ALTER TABLE github_delivery
    ALTER COLUMN body DROP NOT NULL,
    ADD COLUMN body_digest bytea UNIQUE,
    ADD COLUMN attempts integer NOT NULL DEFAULT 0,
    ADD COLUMN retry_at timestamptz,
    ADD COLUMN failed_at timestamptz;

CREATE INDEX github_delivery_pending ON github_delivery (received_at)
    WHERE processed_at IS NULL AND failed_at IS NULL;

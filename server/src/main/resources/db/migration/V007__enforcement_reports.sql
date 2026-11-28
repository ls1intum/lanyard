CREATE TABLE failure_recipient (
    task_id uuid NOT NULL,
    failed_at timestamptz NOT NULL,
    recipient text NOT NULL,
    PRIMARY KEY (task_id, failed_at, recipient)
);
CREATE TABLE admin_alert (
    key text PRIMARY KEY,
    subject text NOT NULL,
    body text NOT NULL,
    sent_at timestamptz
);
ALTER TABLE conduct_copy ADD COLUMN first_attempt_at timestamptz;

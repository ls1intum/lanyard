CREATE TABLE user_account (
    id uuid PRIMARY KEY,
    tum_id text NOT NULL UNIQUE CHECK (length(tum_id) BETWEEN 1 AND 100 AND tum_id = lower(trim(tum_id))),
    name text,
    email text,
    last_sign_in_at timestamptz,
    last_platform_admin boolean NOT NULL DEFAULT false,
    picture_confirmed_at timestamptz
);
CREATE TABLE linked_account (
    user_id uuid PRIMARY KEY REFERENCES user_account(id),
    github_id bigint NOT NULL UNIQUE CHECK (github_id > 0),
    login text NOT NULL,
    linked_at timestamptz NOT NULL
);

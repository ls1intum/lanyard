ALTER TABLE github_repository
    ADD COLUMN developers_role_task_id uuid,
    ADD COLUMN maintainers_role_task_id uuid;

CREATE TABLE github_repository_name (
    github_repo_id bigint PRIMARY KEY,
    github_org_id bigint NOT NULL,
    full_name text NOT NULL
);

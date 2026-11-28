CREATE TABLE github_org (
    id uuid PRIMARY KEY,
    github_id bigint NOT NULL UNIQUE,
    login text NOT NULL,
    installation_id bigint,
    state text NOT NULL CHECK (state IN ('WAITING_FOR_INSTALLATION','READY','PROBLEM')),
    last_check_at timestamptz,
    problem text
);
CREATE TABLE project (
    id uuid PRIMARY KEY,
    organization_id uuid NOT NULL REFERENCES github_org(id),
    name text NOT NULL,
    description text NOT NULL,
    accepts_requests boolean NOT NULL DEFAULT true
);
CREATE UNIQUE INDEX project_org_name ON project(organization_id, lower(name));
CREATE TABLE github_resource (
    project_id uuid PRIMARY KEY REFERENCES project(id),
    parent_team_id bigint
);
CREATE TABLE github_team (
    project_id uuid NOT NULL REFERENCES github_resource(project_id),
    organization_id uuid NOT NULL REFERENCES github_org(id),
    role text NOT NULL CHECK (role IN ('DEVELOPER','MAINTAINER')),
    name text NOT NULL,
    slug text NOT NULL,
    github_team_id bigint UNIQUE,
    PRIMARY KEY (project_id, role),
    UNIQUE (organization_id, slug)
);
CREATE TABLE github_repository (
    project_id uuid NOT NULL REFERENCES github_resource(project_id),
    github_repo_id bigint NOT NULL,
    full_name text NOT NULL,
    developers_role_set boolean NOT NULL DEFAULT false,
    maintainers_role_set boolean NOT NULL DEFAULT false,
    PRIMARY KEY (project_id, github_repo_id)
);

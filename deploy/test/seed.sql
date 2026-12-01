-- Sample data for the local test stack (deploy/compose.test.yaml). Run it with deploy/test/seed.sh.
--
-- It links the stubbed GitHub org `sandbox` (deploy/test/github-stubs) and adds four projects, a maintainer
-- appointment for the Keycloak user `maintainer`, GitHub links for `maintainer` and `admin`, and six students who
-- cannot sign in but fill the review queue and the member lists. The Keycloak user `student` is left untouched, so
-- the account setup and the request flow can be tried from the start.
--
-- The script is idempotent: running it again adds nothing that is already there. Rows that sign-in or the web
-- client created before are kept.

BEGIN;

CREATE TEMP TABLE seed_person (tum_id text PRIMARY KEY, name text, email text, github_id bigint, login text);
INSERT INTO seed_person VALUES
    ('maintainer', 'Maintainer Tester', 'maintainer@example.test', 301, 'sandbox-maintainer'),
    ('admin', 'Admin Tester', 'admin@example.test', 302, 'sandbox-admin'),
    ('ab12cde', 'Lena Hofmann', 'lena.hofmann@example.test', 401, 'lena-hofmann'),
    ('ab34fgh', 'Jonas Weber', 'jonas.weber@example.test', 402, 'jonas-weber'),
    ('ac56ijk', 'Mira Schulz', 'mira.schulz@example.test', 403, 'mira-schulz'),
    ('ad78lmn', 'Elias Wagner', 'elias.wagner@example.test', 404, 'elias-wagner'),
    ('ae90opq', 'Sofia Becker', 'sofia.becker@example.test', 405, 'sofia-becker'),
    ('af13rst', 'Noah Fischer', 'noah.fischer@example.test', 406, 'noah-fischer');

CREATE TEMP TABLE seed_project (key text PRIMARY KEY, name text, description text, accepts_requests boolean,
    repo_id bigint, repo_name text, developers_team_id bigint, maintainers_team_id bigint);
INSERT INTO seed_project VALUES
    ('artemis', 'Artemis', 'Interactive learning with automated feedback for programming exercises', true,
        42, 'sandbox/artemis', 9001, 9002),
    ('hyperion', 'Hyperion', 'AI-supported creation and review of exercises', true,
        43, 'sandbox/hyperion', 9003, 9004),
    ('athena', 'Athena', 'Semi-automated assessment of text and modeling submissions', true,
        44, 'sandbox/athena', 9005, 9006),
    ('apollon', 'Apollon', 'UML modeling editor; requests are switched off', false,
        41, 'sandbox/demo', 9007, 9008);

-- kind: MAINTAINER (appointed by admin), MEMBER (approved and joined), PENDING, REJECTED, EXPIRED.
-- `days` is when it started, counted back from today; `length` is how long the membership runs from that day.
CREATE TEMP TABLE seed_access (tum_id text, project text, kind text, days int, length interval, note text);
INSERT INTO seed_access VALUES
    ('maintainer', 'artemis', 'MAINTAINER', 30, interval '6 months', null),
    ('maintainer', 'hyperion', 'MAINTAINER', 30, interval '6 months', null),
    ('ab12cde', 'athena', 'MAINTAINER', 60, interval '6 months', null),
    ('ab12cde', 'apollon', 'MAINTAINER', 60, interval '6 months', null),
    ('ab34fgh', 'artemis', 'MEMBER', 90, interval '12 months', null),
    ('ac56ijk', 'artemis', 'MEMBER', 355, interval '12 months', null),
    ('ad78lmn', 'artemis', 'PENDING', 2, null, null),
    ('ae90opq', 'artemis', 'PENDING', 1, null, null),
    ('af13rst', 'hyperion', 'PENDING', 0, null, null),
    ('ab34fgh', 'hyperion', 'REJECTED', 20, null, 'Please request access to Artemis; Hyperion is full this term.'),
    ('ad78lmn', 'athena', 'EXPIRED', 400, interval '12 months', null);

-- The GitHub org and the repositories the stub serves.
INSERT INTO github_org (id, github_id, login, installation_id, state, last_check_at)
VALUES (gen_random_uuid(), 1000, 'sandbox', 5000, 'READY', now())
ON CONFLICT (github_id) DO UPDATE SET installation_id = 5000, state = 'READY', last_check_at = now(), problem = null;

INSERT INTO github_installation (id, github_org_id, login, paused) VALUES (5000, 1000, 'sandbox', false)
ON CONFLICT (id) DO UPDATE SET paused = false;

INSERT INTO github_repository_name (github_repo_id, github_org_id, full_name)
SELECT repo_id, 1000, repo_name FROM seed_project
ON CONFLICT DO NOTHING;

-- Projects with their repository and both teams, already set up on GitHub.
INSERT INTO project (id, organization_id, name, description, accepts_requests)
SELECT gen_random_uuid(), o.id, s.name, s.description, s.accepts_requests
FROM seed_project s, github_org o WHERE o.github_id = 1000
ON CONFLICT DO NOTHING;

CREATE TEMP VIEW seeded_project AS
SELECT s.*, p.id AS project_id, p.organization_id
FROM seed_project s
JOIN project p ON lower(p.name) = lower(s.name)
JOIN github_org o ON o.id = p.organization_id AND o.github_id = 1000;

INSERT INTO github_resource (project_id) SELECT project_id FROM seeded_project
ON CONFLICT DO NOTHING;

INSERT INTO github_team (project_id, organization_id, role, name, slug, github_team_id)
SELECT project_id, organization_id, 'DEVELOPER', key || '-developers', key || '-developers', developers_team_id
FROM seeded_project
UNION ALL
SELECT project_id, organization_id, 'MAINTAINER', key || '-maintainers', key || '-maintainers', maintainers_team_id
FROM seeded_project
ON CONFLICT DO NOTHING;

INSERT INTO github_repository (project_id, github_repo_id, full_name, developers_role_set, maintainers_role_set)
SELECT project_id, repo_id, repo_name, true, true FROM seeded_project
ON CONFLICT DO NOTHING;

-- People. An account that signed in before keeps its name and email; Keycloak users claim theirs at first sign-in.
INSERT INTO user_account (id, tum_id, name, email)
SELECT gen_random_uuid(), tum_id, name, email FROM seed_person
ON CONFLICT (tum_id) DO NOTHING;

INSERT INTO linked_account (user_id, github_id, login, linked_at)
SELECT u.id, s.github_id, s.login, now() - interval '90 days'
FROM seed_person s JOIN user_account u USING (tum_id)
ON CONFLICT DO NOTHING;

UPDATE user_account u SET picture_confirmed_at = l.linked_at
FROM seed_person s, linked_account l
WHERE u.tum_id = s.tum_id AND l.user_id = u.id AND l.github_id = s.github_id AND u.picture_confirmed_at IS NULL;

-- Grants and memberships. The IDs are derived from the row, so a second run finds them.
CREATE TEMP VIEW seeded_access AS
SELECT a.*, u.id AS user_id, p.project_id, p.organization_id,
    (SELECT id FROM user_account WHERE tum_id = 'admin') AS admin_id,
    (SELECT id FROM user_account WHERE tum_id = 'maintainer') AS maintainer_id,
    date_trunc('day', now()) - make_interval(days => a.days) AS started,
    md5('lanyard-seed-grant:' || a.tum_id || ':' || a.project || ':' || a.kind)::uuid AS grant_id,
    md5('lanyard-seed-membership:' || a.tum_id || ':' || a.project || ':' || a.kind)::uuid AS membership_id
FROM seed_access a
JOIN user_account u USING (tum_id)
JOIN seeded_project p ON p.key = a.project;

INSERT INTO access_grant (id, user_id, project_id, origin, kind, status, requested_at, decided_at, decided_by,
    rejection_comment, duration, ends_at)
SELECT grant_id, user_id, project_id,
    CASE kind WHEN 'MAINTAINER' THEN 'ASSIGNED' ELSE 'REQUESTED' END,
    'NEW',
    CASE kind WHEN 'PENDING' THEN 'PENDING' WHEN 'REJECTED' THEN 'REJECTED' ELSE 'APPROVED' END,
    started - interval '1 day',
    CASE WHEN kind = 'PENDING' THEN null ELSE started - interval '1 day' + interval '3 hours' END,
    CASE kind WHEN 'PENDING' THEN null WHEN 'MAINTAINER' THEN admin_id ELSE maintainer_id END,
    note,
    CASE WHEN kind = 'MAINTAINER' THEN null ELSE 'P12M' END,
    CASE WHEN kind = 'MAINTAINER' THEN started + length END
FROM seeded_access
ON CONFLICT DO NOTHING;

INSERT INTO conduct_acceptance (grant_id, accepted_at, source_url, sha256)
SELECT a.grant_id, a.started - interval '1 day', 'https://github-stub:8443/conduct',
    coalesce((SELECT sha256 FROM conduct_copy WHERE sha256 IS NOT NULL),
        encode(sha256(convert_to('<main><h1>Code of conduct</h1><p>Treat everyone with respect.</p></main>', 'UTF8')),
            'hex'))
FROM seeded_access a
WHERE a.kind <> 'MAINTAINER' AND EXISTS (SELECT 1 FROM access_grant g WHERE g.id = a.grant_id)
ON CONFLICT DO NOTHING;

INSERT INTO membership (id, user_id, organization_id, project_id, role, status, grant_id, starts_at, ends_at,
    ended_at, end_reason)
SELECT membership_id, user_id, organization_id, project_id,
    CASE kind WHEN 'MAINTAINER' THEN 'MAINTAINER' ELSE 'DEVELOPER' END,
    CASE kind WHEN 'EXPIRED' THEN 'ENDED' ELSE 'ACTIVE' END,
    grant_id, started, started + length,
    CASE WHEN kind = 'EXPIRED' THEN started + length END,
    CASE WHEN kind = 'EXPIRED' THEN 'EXPIRED' END
FROM seeded_access a
WHERE kind IN ('MAINTAINER', 'MEMBER', 'EXPIRED') AND EXISTS (SELECT 1 FROM access_grant g WHERE g.id = a.grant_id)
ON CONFLICT DO NOTHING;

COMMIT;

SELECT p.name AS project, p.accepts_requests,
    (SELECT string_agg(u.tum_id, ', ' ORDER BY u.tum_id) FROM membership m JOIN user_account u ON u.id = m.user_id
        WHERE m.project_id = p.id AND m.role = 'MAINTAINER' AND m.status = 'ACTIVE') AS maintainers,
    (SELECT count(*) FROM membership m
        WHERE m.project_id = p.id AND m.role = 'DEVELOPER' AND m.status = 'ACTIVE') AS members,
    (SELECT count(*) FROM access_grant g WHERE g.project_id = p.id AND g.status = 'PENDING') AS pending_requests
FROM project p ORDER BY p.name;

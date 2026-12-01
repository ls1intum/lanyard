---
title: Project members API
sidebar_position: 5
---

# Project members API

External services can read a project's current memberships over HTTPS. The shared secret grants read access to every project in the deployment. Supply it only to services authorized to process members' TUM IDs, names, and email addresses.

## Enable access

Create `deploy/secrets/project-members-api-secret` on the deployment host with a dedicated random token. For example, generate 32 random bytes as a hexadecimal string in a new file.

```sh
(
  umask 077
  token=$(openssl rand -hex 32) || exit 1
  printf '%s' "$token" > deploy/secrets/project-members-api-secret
)
```

Give application server UID 10001 read access to the file. Add an optional `deploy/compose.members.yaml` override to mount it as `/run/secrets/project-members-api-secret`.

```yaml
services:
  server:
    secrets:
      - project-members-api-secret
secrets:
  project-members-api-secret:
    file: ./secrets/project-members-api-secret
```

Include the override when starting or updating the service.

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml -f deploy/compose.members.yaml up -d --wait
```

The endpoint stays disabled when the secret is absent. To disable it again, recreate the application server without the override.

## Read a project's members

Use the project UUID from its Lanyard URL and send the integration secret as a bearer token. The request uses machine credentials independently of web client sign-in. In this example, the calling service supplies the token through `LANYARD_PROJECT_MEMBERS_TOKEN`.

```sh
curl --fail-with-body --silent --show-error \
  --header "Authorization: Bearer ${LANYARD_PROJECT_MEMBERS_TOKEN}" \
  'https://lanyard.example.org/api/projects/00112233-4455-6677-8899-aabbccddeeff/members'
```

A `200 OK` response contains a JSON array with one item per active membership, ordered by TUM ID and then role. A person holding both roles appears twice. A membership appears only while its status is `ACTIVE` and its end time is in the future. `name` and `email` can be `null` when the corresponding identity claim is unavailable.

```json
[
  {
    "tumId": "ab12cde",
    "name": "Alex Example",
    "email": "alex@example.org",
    "role": "developer"
  },
  {
    "tumId": "xy34zab",
    "name": "Sam Example",
    "email": null,
    "role": "maintainer"
  }
]
```

An existing project with no active memberships returns `[]`. A missing or invalid token, including when the endpoint is disabled, returns `401 Unauthorized` with code `invalid_project_members_token` and `WWW-Authenticate: Bearer`. A valid token with an unknown or malformed project UUID returns `404 Not Found` with code `not_found`. Responses include `Cache-Control: no-store`.

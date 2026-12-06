# Contract: Commands, Compose services and CI checks

**Feature**: `specs/001-skeleton`

Later specs, the agent files and the skills rely on these names. Changing one is a change to this contract and to `AGENTS.md`.

## Commands

| Command | Where | Does |
|---|---|---|
| `./gradlew build` | `server/` | Compile, unit tests, `ArchitectureTests`, integration tests, OpenAPI drift check, dependency check |
| `./gradlew updateApi` | `server/` | Writes `api/openapi.json` from the running server |
| `./gradlew generateApiClient` | `server/` | Writes `client/src/api/generated/` from `api/openapi.json` |
| `./gradlew bootRun --args='--spring.profiles.active=dev'` | `server/` | Server against the local database |
| `pnpm dev` | `client/` | Vite dev server with a proxy for `/api`, `/login`, `/github` to `localhost:8080` |
| `pnpm build`, `pnpm test`, `pnpm lint`, `pnpm lint:css`, `pnpm typecheck`, `pnpm format:check` | `client/` | As named; warnings fail |
| `pnpm generate:api` | `client/` | Calls `./gradlew generateApiClient`, then Prettier |
| `pnpm test:e2e` | `client/` | Playwright against `deploy/compose.test.yaml` |
| `docker compose -f deploy/compose.yaml up` | root | Production-like stack |
| `docker compose -f deploy/compose.test.yaml up` | root | End-to-end stack |

## Compose services

| Service | Image | Ports published | Notes |
|---|---|---|---|
| `proxy` | `nginx` (stock, configured from `deploy/proxy/`) | 80, 443 | Terminates TLS, applies HSTS and rate limits, forwards to `server`; does not forward `/actuator`, `/test` or `/v3` |
| `server` | `ghcr.io/ls1intum/lanyard` | none | Application server and web client build (fallback to `index.html` for client routes); health checks on liveness and readiness |
| `db` | `postgres:18` | none | Volume for the data |
| `keycloak` (test only) | Keycloak | 8081 in tests | Imports the test realm |
| `github-stub` (test only) | WireMock | none | Mappings in `deploy/test/github-stubs/` |

## Test-only endpoint

| Method | Path | Profile | Body | Does |
|---|---|---|---|---|
| POST | `/test/clock` | `e2e` only | `{ "set": "<ISO instant>" }` or `{ "shift": "<ISO duration>" }` | Moves the server's `Clock` |

## CI checks (`ci.yml`)

1. Server: `./gradlew build --warning-mode=fail`.
2. Client: `pnpm install --frozen-lockfile`, `format:check`, `lint`, `lint:css`, `typecheck`, `test`, `build`.
3. API client drift: `pnpm generate:api` and `git diff --exit-code client/src/api/generated api/openapi.json`.
4. Build the `lanyard` image for `compose.test.yaml`, start the test stack and run `pnpm test:e2e`.
5. On `main`, version tags and eligible same-repository pull requests, call the pinned shared Docker workflow to build and publish from the CI commit after the checks pass. See [PROJECT_LAYOUT.md](https://github.com/ls1intum/lanyard/blob/eefc9ef/PROJECT_LAYOUT.md#4-deployment-files-and-ci) for publication and attestation details.

`nightly.yml` scans the lockfiles on `main` with OSV, so a new advisory does not block unrelated pull requests.

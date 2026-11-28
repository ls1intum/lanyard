# Quickstart: Skeleton (C0)

**Feature**: `specs/001-skeleton`

A validation guide, not implementation code. It assumes the phases of [plan.md](plan.md) are done.

---

## Prerequisites

Java 25, Node.js 26 with pnpm 12, Docker. A fresh clone of the repository.

```bash
cd server && ./gradlew build
cd ../client && pnpm install --frozen-lockfile && pnpm build
cd .. && docker compose -f deploy/compose.yaml up --build
```

The last command needs the placeholder secret files of `deploy/secrets/README.md` (any values for local use).

---

## Scenario 1 — The stack runs (US1)

1. Open `https://localhost/`. **Expect**: the Lanyard header, the skip link and the footer; no console errors.
2. Switch to dark mode, reload. **Expect**: still dark; no flash of the light theme.
3. Run `docker compose -f deploy/compose.yaml ps`. **Expect**: `server` and `db` show no published ports.
4. Inside the Compose network, call `server:8080/actuator/health/readiness`. **Expect**: `UP`. From the browser, `https://localhost/actuator/health` **Expect**: `404`.
5. Remove `conduct-source-url` from the configuration and start the server. **Expect**: it stops and the log names `lanyard.access.conduct-source-url`.

## Scenario 2 — The module rules hold (US1)

1. Add a class in `access` that imports a class from `identity.internal`. Run `./gradlew build`. **Expect**: `ArchitectureTests` fails and names both classes. Revert.

## Scenario 3 — Drift checks (US3)

1. Add a throwaway `GET /api/ping` controller. Run `./gradlew build`. **Expect**: failure, `api/openapi.json` differs.
2. Run `./gradlew updateApi`, then `pnpm generate:api`. **Expect**: a new operation in `client/src/api/generated/`, formatted and lint-clean.
3. Commit only `api/openapi.json` and push. **Expect**: CI fails on the client drift check. Remove the controller again.

## Scenario 4 — CI and images (US2)

1. Open a pull request that adds an unused variable in the client. **Expect**: `pnpm lint` fails CI.
2. Merge a clean pull request. **Expect**: `ghcr.io/ls1intum/lanyard-server:<sha>` and `ghcr.io/ls1intum/lanyard-proxy:<sha>` exist, each with an attestation (`gh attestation verify`).

## Scenario 5 — Test stack (US4)

1. `docker compose -f deploy/compose.test.yaml up`. Open the Keycloak test realm. **Expect**: `admin1` has `lanyard-admin`; `student1` and `student2` do not.
2. `curl -X POST localhost:<server>/test/clock -d '{"shift":"P395D"}'`. **Expect**: `200`; the server log shows the new time on the next request.
3. Start the production stack and call `/test/clock`. **Expect**: `404`.

## Scenario 6 — Accessibility (FR-017)

1. `pnpm test:e2e`. **Expect**: the smoke test passes in light mode, dark mode and at 390 px width with zero axe violations.

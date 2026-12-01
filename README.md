<img src="docs/static/img/lanyard.svg" alt="" width="72" height="72">

# Lanyard

Lanyard gives people with a TUM account time-limited access to AET GitHub projects. Project maintainers review developer requests. Lanyard provisions approved access through a GitHub App and removes it at expiry.

## Run locally

Use Java 25, Node.js 26, pnpm 12, and Docker Compose.

```sh
./deploy/test/prepare.sh
docker compose -f deploy/compose.test.yaml up -d --build --wait
```

Open [localhost:3000](http://localhost:3000). The local Keycloak realm has `student`, `maintainer`, and `admin` accounts. Their test password is `lanyard-test`.

The database starts empty, so `maintainer` and `admin` see what `student` sees, apart from the admin's Manage menu. To fill it with sample data, run:

```sh
./deploy/test/seed.sh
```

The seed links the stubbed GitHub org `sandbox` and adds four projects, pending requests, members, and a maintainer appointment for `maintainer` on Artemis and Hyperion. It leaves `student` untouched, so the account setup and the request flow start from the beginning. Running it again adds nothing.

## Build and verify

```sh
(cd server && ./gradlew build --warning-mode=fail)
(cd client && pnpm install --frozen-lockfile && pnpm test && pnpm build)
cd client && pnpm exec playwright install chromium && pnpm test:e2e
```

The server suite starts PostgreSQL 18 with Testcontainers. Add `LANYARD_E2E_BASE_URL=http://localhost:3000` to run the browser suite against Compose.

When an endpoint changes, run `./gradlew updateApi` in `server/` and `pnpm generate:api` in `client/`. Follow the [generator setup](docs/operations/README.md#regenerate-the-api-client) on a fresh machine.

## Documentation

Read the [Lanyard guides](https://docs.lanyard.aet.cit.tum.de/) online.

[User](docs/user/README.md) · [Maintainer](docs/maintainer/README.md) · [Platform admin](docs/admin/README.md) · [Operations](docs/operations/README.md) · [MVP specs](specs/README.md)

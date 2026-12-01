---
name: add-endpoint
description: Add or change a Lanyard REST endpoint.
---

1. Put the domain operation in its owning module. Delegate authorization to `PermissionCheck`.
2. Add a Web API controller method and typed input and output. Add role and error cases to the server tests.
3. Run `./gradlew updateApi` in `server` and `pnpm generate:api` in `client`. Commit both generated outputs with the server change.

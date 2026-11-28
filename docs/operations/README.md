# Operate Lanyard

Run `docker compose --env-file deploy/.env -f deploy/compose.yaml up -d` on the Linux VM. Set the public HTTPS URL, Keycloak issuer/client ID, GitHub App client ID/slug, HTTPS code of conduct URL, and mail relay/sender in `deploy/.env`. See [secret files](../../deploy/secrets/README.md) and the [GitHub App registration and staging checks](../../GITHUB_APP.md).

Set the Keycloak redirect URI to `https://<host>/login/callback` and the post-logout redirect to `https://<host>/`. Include the Lanyard client in the access token audience and expose the configured TUM ID, name, email, and client roles. Set the GitHub App callback to `/github/callback`, setup URL to `/github/installed`, and webhook URL to `/webhooks/github`, all on the public host.

Readiness includes PostgreSQL. Run `docker compose -f deploy/compose.yaml logs server` for application and job errors. Back up PostgreSQL and the secret files, and test restoration before production. CI builds and publishes images. Set `IMAGE_TAG` to the verified release or commit before pulling and starting services.

## Upgrade an existing database

1. Back up the database and stop the application server. Create the new database secret files. If the original Compose file initialized PostgreSQL with `POSTGRES_USER=lanyard`, set `LANYARD_DB_ADMIN_USER=lanyard` and put the previous database password in `db-admin-password`.
2. Start only `db` with the new Compose file. Run `docker compose --env-file deploy/.env -f deploy/compose.yaml exec -u postgres db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d lanyard -f /docker-entrypoint-initdb.d/10-lanyard-roles.sql'` to create the new roles and transfer the application tables. Run this on the dedicated Lanyard database.
3. Run `docker compose --env-file deploy/.env -f deploy/compose.yaml run --rm migrate`. Before starting the application server, verify the issuer and `sub` for each previously signed-in account against the authoritative Keycloak identities. Set `user_account.oidc_issuer` and `user_account.oidc_subject` together for each verified row. Leave ambiguous rows unbound and resolve them with the identity provider. Maintainer placeholders that have never signed in bind at their first verified sign-in.
4. Rotate the webhook secret in the GitHub App and update `deploy/secrets/github-webhook-secret` before starting the stack. Rotation invalidates signatures on old deliveries whose identifiers are already gone. Existing browser sessions require a fresh sign-in.

## Jobs

| Job | Default |
| --- | --- |
| Provisioning, webhook inbox | Every 1 and 2 seconds |
| Invitation watcher, failure mail | Every 15 minutes |
| Catch up on unapplied outcomes | Every minute |
| Expiry, code of conduct refresh | At startup and every hour |
| Retry failed tasks | 02:00 Europe/Berlin |
| Code of conduct outage check | 09:00 Europe/Berlin |

## Regenerate the API client

Check out [the pinned TUM React generator revision](https://github.com/ls1intum/openapi-generator-react/tree/f017f98b350852b5df5a7a42b965e411c9d8c3f1) and run `./gradlew jar` in that checkout. Point Gradle at the built JAR and regenerate the client.

```sh
(cd server && ./gradlew updateApi)
export ORG_GRADLE_PROJECT_reactGeneratorJar=/absolute/path/to/build/libs/openapi-generator-react-0.1.0.jar
(cd client && pnpm generate:api)
```

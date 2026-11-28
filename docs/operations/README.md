# Operate Lanyard

Run `docker compose --env-file deploy/.env -f deploy/compose.yaml up -d` on the Linux VM. Set the public HTTPS URL, Keycloak issuer/client ID, GitHub App client ID/slug, HTTPS code of conduct URL, and mail relay/sender in `deploy/.env`. See [secret files](../../deploy/secrets/README.md) and the [GitHub App registration and staging checks](../../GITHUB_APP.md).

Set the Keycloak redirect URI to `https://<host>/login/callback` and the post-logout redirect to `https://<host>/`. Include the Lanyard client in the access token audience and expose the configured TUM ID, name, email, and client roles. Set the GitHub App callback to `/github/callback`, setup URL to `/github/installed`, and webhook URL to `/webhooks/github`, all on the public host.

Readiness includes PostgreSQL. Run `docker compose -f deploy/compose.yaml logs server` for application and job errors. Back up PostgreSQL and the secret files, and test restoration before production. CI builds and publishes images. Set `IMAGE_TAG` to the verified release or commit before pulling and starting services.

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

Until the TUM React generator is available on Maven Central, check out [the pinned generator revision](https://github.com/ls1intum/openapi-generator-react/tree/f017f98b350852b5df5a7a42b965e411c9d8c3f1) and run its `./gradlew publishToMavenLocal`. Then run:

```sh
(cd server && ./gradlew updateApi)
(cd client && pnpm generate:api)
```

A reviewed local JAR can also be passed with `ORG_GRADLE_PROJECT_reactGeneratorJar=/absolute/path/to/generator.jar`.

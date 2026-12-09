---
title: Deploy and operate Lanyard
sidebar_position: 5
---

# Deploy and operate Lanyard

## Configure the providers

1. Create a confidential OpenID Connect client in AET Keycloak. Enable the authorization code flow with PKCE using S256. Register `https://<app-host>/login/callback` for sign-in and `https://<app-host>/` for sign-out.
2. Include the Lanyard client ID in the access token audience. Map the TUM ID from the authoritative TUM identity provider. Disable username editing and self-registration in the Lanyard realm. Expose the name and email claims, and assign the `lanyard-admin` client role to platform admins.
3. [Register the GitHub App](./github-app.md) and set its callback, setup, and webhook addresses on the application host.
4. Obtain the public HTTPS URL for the AET code of conduct and the SMTP relay details. Use the final URL if the publisher redirects to another origin.

## Set the Compose environment

Create `deploy/.env` with these values:

| Variable | Value |
| --- | --- |
| `IMAGE_TAG` | Verified release tag or full commit SHA to run |
| `LANYARD_PUBLIC_URL` | Public HTTPS address of the application |
| `LANYARD_KEYCLOAK_ISSUER_URI` | Keycloak realm issuer URI |
| `LANYARD_KEYCLOAK_CLIENT_ID` | Confidential OIDC client ID |
| `LANYARD_GITHUB_CLIENT_ID` | Client ID from the GitHub App registration |
| `LANYARD_GITHUB_APP_SLUG` | App slug shown in the GitHub App URL |
| `LANYARD_ACCESS_CONDUCT_SOURCE_URL` | Public HTTPS conduct page |
| `LANYARD_MAIL_RELAY_HOST` | SMTP relay hostname |
| `LANYARD_MAIL_FROM` | Sender address of all Lanyard mails |
| `LANYARD_MAIL_USERNAME` | Relay username if required |
| `LANYARD_LDAP_URL` | Optional. TUM directory (LDAP) for the TUM ID lookup, such as `ldaps://iauth.tum.de` |
| `LANYARD_LDAP_BASE` | Search base of the people in the directory, such as `ou=users,ou=data,ou=prod,ou=iauth,dc=tum,dc=de` |
| `LANYARD_LDAP_BIND_DN` | Bind DN of the directory service account; leave empty for an anonymous bind |

Without `LANYARD_LDAP_URL`, the TUM ID lookup that appears while you appoint a maintainer lists only people who have used Lanyard, and says that the TUM directory is not connected. With it, Lanyard also searches the directory for TUM IDs, first and last names and email addresses (attributes `uid`, `imVorname`, `sn` and `imHauptEMail`; change them with `LANYARD_LDAP_ATTRIBUTES_*`). Lanyard only reads the directory and stores nothing from it. Put the service account's password in the `ldap-password` secret file and mount it through a Compose override, as for the project members API secret.

Place credentials in `deploy/secrets/`. Create `db-password` for the `lanyard` database user, which owns the schema; the application server applies the Liquibase changelog with it at start. Also create `cookie-signing-key`, `keycloak-client-secret`, `github-app-private-key`, `github-app-client-secret`, `github-webhook-secret`, `mail-password`, `tls-cert`, and `tls-key`. Use a cookie-signing key of at least 32 random bytes.

Give each container read access only to its mounted secret files. PostgreSQL runs as UID 999, the application server runs as UID 10001, and nginx runs as UID 101. The TLS private key must be readable by UID 101.

## Start the service

The `lanyard` image in the GitHub Container Registry contains the application server and web client. After the CI checks pass, the shared organization workflow builds from the CI commit and publishes native `linux/amd64` and `linux/arm64` images in the same run.

| Build | Image tags |
| --- | --- |
| Same-repository pull request from an author other than Dependabot | `pr-<number>` |
| `main` | `main`, `latest` and full commit SHA |
| Stable release | `vX.Y.Z` and full commit SHA |
| Prerelease | Version tag such as `vX.Y.Z-rc.1` and full commit SHA |

Fork and Dependabot pull requests run the CI checks with a read-only token and skip image publication.

Set `IMAGE_TAG` to a verified release tag or full commit SHA for production.

To release, set the new version in `server/build.gradle.kts`, `client/package.json` and `docs/package.json` (the server build fails while they differ), merge, and push the tag `v<version>` on that commit. CI rejects a tag that differs from `server/build.gradle.kts`.

Each GitHub release carries the standalone `lanyard-<version>.jar` built from the tagged commit, with the web client inside, and a `SHA256SUMS` file. The JAR needs Java 25 and the same configuration and secret files as the container. Check its provenance with `gh attestation verify lanyard-<version>.jar --repo ls1intum/lanyard`. Compose runs the container image.

From the repository root on the deployment host, run:

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml pull
docker compose --env-file deploy/.env -f deploy/compose.yaml up -d --wait
```

A stock nginx container redirects port 80 to HTTPS, terminates TLS, applies HSTS and rate limits on port 443, and forwards everything else to the `lanyard` container. Its configuration is in `deploy/proxy/`. The application server, PostgreSQL, and health endpoints stay on container networks. Use an authorized GHCR account on the deployment host if the images require authentication.

## Check the service

After a new deployment, verify TUM sign-in and GitHub linking with the staging providers. Check the App installation from Lanyard, create a test project, and confirm that a request can progress through invitation and membership. Check delivery of SMTP error reports before relying on them.

To see which build ran when, read the start log. Each start of the application server adds a row with the time, the Lanyard version and the Git commit of the image:

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml exec db sh -c \
  'psql -U "$POSTGRES_USER" -d lanyard -c "SELECT started_at, version, commit_hash FROM server_start ORDER BY id DESC LIMIT 10"'
```

The server log shows the same at each start, in the line `Lanyard <version> started from commit <sha>`, and the web client footer shows the version and short commit.

| Symptom | Check |
| --- | --- |
| The server is unhealthy | Read the server logs and confirm PostgreSQL, migrations, and the mounted secret files. |
| Sign-in works, but **Manage → Organizations** is missing | Check that the current Keycloak token carries the `lanyard-admin` client role. Sign in again after changing the role. |
| Lanyard cannot match a TUM account | Verify the user's TUM ID, issuer, and subject in Keycloak. Existing accounts need a verified subject before signing in after the upgrade. |
| Projects stop accepting requests after a GitHub change | Check the App installation first, then team setup and the active maintainer list. |
| The code of conduct is unavailable | Check the configured HTTPS source and server connectivity. Lanyard keeps the most recent successful copy and refreshes it hourly. |
| No failure reports or alerts arrive | Open **Manage → Organizations** and select **Send test mail**. Lanyard sends a mail to your own address at once and shows an error if the relay refuses it. Check `LANYARD_MAIL_*`, `mail-password` and the relay logs. |
| GitHub changes keep failing | Check the installation and team. Review the failure email and server logs. Eligible failed tasks are requeued daily at 02:00 Europe/Berlin. |

Back up the PostgreSQL volume and the secret files separately. Test restoring both before running the service in production.

Platform admins receive alert emails for 24 hours after signing in. A request or refresh with a token that lacks the admin role removes the recipient from subsequent admin emails.

The MVP retains audit events, request details, and user accounts until an operator removes them. GitHub webhook bodies are cleared seven days after processing or after the final failed attempt. Lanyard keeps the delivery identifiers and fingerprints for deduplication. Check server logs for deliveries parked after five failed attempts.

---
title: Deploy and operate Lanyard
sidebar_position: 4
---

# Deploy and operate Lanyard

## Configure the providers

1. Create a confidential OpenID Connect client in AET Keycloak. Enable the authorization code flow with PKCE using S256. Register `https://<app-host>/login/callback` for sign-in and `https://<app-host>/` for sign-out.
2. Include the Lanyard client ID in the access token audience. Expose the TUM ID, name, and email claims. Assign the `lanyard-admin` client role to platform admins.
3. [Register the GitHub App](./github-app.md) and set its callback, setup, and webhook addresses on the application host.
4. Obtain the public HTTPS URL for the AET code of conduct and the SMTP relay details.

## Set the Compose environment

Create `deploy/.env` with these values:

| Variable | Value |
| --- | --- |
| `IMAGE_TAG` | Release or tested commit SHA to run |
| `LANYARD_PUBLIC_URL` | Public HTTPS address of the application |
| `LANYARD_KEYCLOAK_ISSUER_URI` | Keycloak realm issuer URI |
| `LANYARD_KEYCLOAK_CLIENT_ID` | Confidential OIDC client ID |
| `LANYARD_GITHUB_CLIENT_ID` | Client ID from the GitHub App registration |
| `LANYARD_GITHUB_APP_SLUG` | App slug shown in the GitHub App URL |
| `LANYARD_ACCESS_CONDUCT_SOURCE_URL` | Public HTTPS conduct page |
| `LANYARD_MAIL_RELAY_HOST` | SMTP relay hostname |
| `LANYARD_MAIL_FROM` | Sender address for failure alerts |
| `LANYARD_MAIL_USERNAME` | Relay username if required |

Place credentials in the deployment host's `deploy/secrets/` directory. Create the files `db-password`, `cookie-signing-key`, `keycloak-client-secret`, `github-app-private-key`, `github-app-client-secret`, `github-webhook-secret`, `mail-password`, `tls-cert`, and `tls-key`. Use a cookie-signing key of at least 32 random bytes. The server container runs as UID 10001 and needs read access to its mounted files.

## Start the service

The Docker workflow builds and tests the images in CI. After successful CI on `main` or a version tag, the publishing workflow pushes `lanyard-server` and `lanyard-proxy` to the GitHub Container Registry. It tags both images with the commit SHA and with the branch or release tag when applicable.

From the repository root on the deployment host, run:

```sh
docker compose --env-file deploy/.env -f deploy/compose.yaml pull
docker compose --env-file deploy/.env -f deploy/compose.yaml up -d --wait
```

The proxy serves the app on ports 80 and 443. The server, PostgreSQL database, and internal health endpoints stay on the container network. Use an authorized GHCR account on the deployment host if the images require authentication.

## Check the service

After a new deployment, verify TUM sign-in and GitHub linking with the staging providers. Check the App installation from Lanyard, create a test project, and confirm that a request can progress through invitation and membership. Check delivery of SMTP error reports before relying on them.

| Symptom | Check |
| --- | --- |
| The server is unhealthy | Read the server logs and confirm PostgreSQL, migrations, and the mounted secret files. |
| Sign-in works, but **Manage → Organizations** is missing | Check that the current Keycloak token carries the `lanyard-admin` client role. Sign in again after changing the role. |
| Projects stop accepting requests after a GitHub change | Check the App installation first, then team setup and the active maintainer list. |
| The code of conduct is unavailable | Check the configured HTTPS source and server connectivity. Lanyard keeps the most recent successful copy and refreshes it hourly. |
| GitHub changes keep failing | Check the installation and team. Review the failure email and server logs. Eligible failed tasks are requeued daily at 02:00 Europe/Berlin. |

Back up the PostgreSQL volume and the secret files separately. Test restoring both before running the service in production.

# Production secrets

Create these files beside this README on the deployment host. Spring reads them from `/run/secrets`.

| File | Contents |
| --- | --- |
| `db-password` | Password of the `lanyard` database user |
| `cookie-signing-key` | Random signing key, at least 32 bytes |
| `keycloak-client-secret` | Confidential OIDC client secret |
| `github-app-private-key` | GitHub App RSA private key in PEM format |
| `github-app-client-secret` | GitHub App user authorization secret |
| `github-webhook-secret` | GitHub App webhook signing secret |
| `mail-password` | SMTP credential |
| `tls-cert`, `tls-key` | TLS certificate chain and private key for the nginx proxy |

Restrict access on the host. The application server runs as UID 10001, PostgreSQL as UID 999, and nginx as UID 101. Each process needs read access to its mounted files. PostgreSQL reads `db-password` when it initializes an empty database. Supply local test values with `deploy/test/prepare.sh`.

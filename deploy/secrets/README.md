# Production secrets

Create these files beside this README on the deployment host. Spring reads them from `/run/secrets`.

| File | Contents |
| --- | --- |
| `db-admin-password` | Password for the PostgreSQL bootstrap administrator |
| `db-migration-password` | Password for the Flyway migration role |
| `db-password` | Password for the application database role |
| `cookie-signing-key` | Random signing key, at least 32 bytes |
| `keycloak-client-secret` | Confidential OIDC client secret |
| `github-app-private-key` | GitHub App RSA private key in PEM format |
| `github-app-client-secret` | GitHub App user authorization secret |
| `github-webhook-secret` | GitHub App webhook signing secret |
| `mail-password` | SMTP credential |
| `tls-cert`, `tls-key` | TLS certificate chain and private key for the nginx proxy |

Restrict access on the host. The application server and Flyway migration job run as UID 10001, PostgreSQL as UID 999, and nginx as UID 101. Each process needs read access to its mounted files. PostgreSQL also reads the application and migration passwords when initializing roles. Supply local test values with `deploy/test/prepare.sh`.

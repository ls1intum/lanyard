# Production secrets

Create these files beside this README on the deployment host. Spring reads them from `/run/secrets`.

| File | Contents |
| --- | --- |
| `db-password` | PostgreSQL password |
| `cookie-signing-key` | Random signing key, at least 32 bytes |
| `keycloak-client-secret` | Confidential OIDC client secret |
| `github-app-private-key` | GitHub App RSA private key in PEM format |
| `github-app-client-secret` | GitHub App user authorization secret |
| `github-webhook-secret` | GitHub App webhook signing secret |
| `mail-password` | SMTP credential |
| `tls-cert`, `tls-key` | nginx TLS certificate chain and private key |

Restrict access on the host. The server runs as UID 10001 and needs read access to its mounted files. Supply local test values with `deploy/test/prepare.sh`.

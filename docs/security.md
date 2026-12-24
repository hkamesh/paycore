# Security Baseline

- Passwords use Spring Security Argon2id with Bouncy Castle support.
- JWT access tokens are signed with HS256 using `JWT_SECRET` (minimum 32 bytes); short-lived by default.
- Refresh tokens are random opaque values; only SHA-256 hashes are stored; refresh rotates the old token.
- Stateless API; only explicitly public auth and health endpoints are open.
- Admin endpoints require `ROLE_ADMIN`; no public role assignment or admin bootstrap endpoint exists.
- Owner checks are enforced in wallet and transfer queries/services.
- Secrets must be supplied through environment/secret manager; never commit `.env` or real secrets.
- Do not log passwords, access tokens, refresh tokens or payment credentials.

Before internet exposure: TLS, distributed rate limiting, account lockout/abuse controls, admin bootstrap procedure, refresh-token family reuse detection, immediate access-token revocation if required, DB least-privilege roles, append-only ledger DB privileges/triggers, backup/PITR, monitoring/alerting and independent security testing are required.

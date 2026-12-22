# PayCore

**Secure Payment & Transaction Processing Platform** — a simulated wallet and ledger backend built with Java 21, Spring Boot 3.5, PostgreSQL 17 and Flyway.

> Portfolio engineering demonstration only. It is not a bank, licensed payment service provider or production payment network. Never use real customer funds or sensitive financial data.

## Implemented backend scope

- Registration, login, logout and refresh-token rotation.
- Argon2id password hashing; short-lived signed JWT access tokens; refresh tokens stored as SHA-256 hashes.
- Stateless authentication, role-based admin protection and owner-scoped wallet/transfer access.
- Wallet creation, listing and owner-only lookup.
- Wallet-to-wallet transfers using PostgreSQL row locks with deterministic lock ordering.
- Atomic wallet balance updates, transfer records and paired debit/credit ledger entries.
- Idempotency reservation, request fingerprint validation and completed-response replay. Keys become reusable after 24 hours; expired records are removed lazily on reuse.
- Transaction history, wallet ledger history, admin read APIs and structured API errors.
- Flyway schema migrations, Docker Compose and GitHub Actions Maven verification workflow.

## Stack

Java 21 · Spring Boot 3.5 · Spring Security · PostgreSQL 17 · JDBC · Flyway · JJWT · JUnit 5 · Spring Boot Test · Testcontainers · Docker

## Run locally

Requirements: JDK 21, Maven 3.9+, Docker Desktop (or a local PostgreSQL 17 instance).

1. Copy `.env.example` to `.env` and replace the placeholder database password and JWT secret.
2. Start PostgreSQL:

```powershell
Copy-Item .env.example .env
# Edit .env before starting services
docker compose up -d postgres
```

3. Set the database environment variables in your terminal if needed (PowerShell does not automatically load `.env`):

```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "5432"
$env:DB_NAME = "paycore"
$env:DB_USERNAME = "paycore_app"
$env:DB_PASSWORD = "your-local-db-password"
$env:JWT_SECRET = "replace-with-a-random-secret-at-least-32-bytes-long"
```

4. Build and test, then run:

```powershell
mvn clean verify
mvn spring-boot:run
```

Health check: `GET http://localhost:8080/api/v1/health`.

## Main API

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/v1/auth/register` | Public |
| POST | `/api/v1/auth/login` | Public |
| POST | `/api/v1/auth/refresh` | Public, refresh token required |
| POST | `/api/v1/auth/logout` | Public, refresh token required |
| GET / POST | `/api/v1/wallets` | Authenticated |
| GET | `/api/v1/wallets/{walletId}` | Owner only |
| POST | `/api/v1/transfers` | Authenticated, source owner; requires `Idempotency-Key` |
| GET | `/api/v1/transfers/{transferId}` | Sender or recipient |
| GET | `/api/v1/transactions` | Authenticated user |
| GET | `/api/v1/wallets/{walletId}/ledger` | Wallet owner |
| GET | `/api/v1/admin/users` | Admin |
| GET | `/api/v1/admin/transfers` | Admin |
| GET | `/api/v1/admin/audit-logs` | Admin |

## Transfer consistency design

1. Reserve the owner-scoped idempotency key and compare the request fingerprint on reuse.
2. Lock both wallet rows in UUID order using `SELECT ... FOR UPDATE`.
3. Validate source ownership, wallet status, currency and available funds.
4. Update both balances and insert the transfer, debit/credit ledger entries and audit record.
5. Store the completed response in the same database transaction. A failure rolls the transaction back.

Money is represented with Java `BigDecimal` and PostgreSQL `NUMERIC(19,4)`. Each completed transfer writes a debit and a matching credit.

## Tests and verification

Integration tests use PostgreSQL Testcontainers and cover:
- Transfer balance changes and paired ledger entries.
- Idempotent replay and rejection of a changed payload under the same key.
- Reuse of an expired idempotency key.
- Insufficient-funds rollback and source-wallet ownership.
- Concurrent transfers preventing a source-wallet overdraft.

A health-controller test covers the health response and deny-by-default routing.

**Verification status:** Maven and Docker were unavailable in the environment used for this review, so the project has not been compiled or executed here. No passing-test count or performance benchmark is claimed. The GitHub Actions workflow runs `mvn clean verify`; use its result as the build/test evidence.

## Known limitations / production hardening

- This is an internal simulated ledger; funding, withdrawals, external payment rails, refunds, chargebacks and card processing are out of scope.
- No production deployment or load-test benchmark is claimed.
- Expired idempotency rows are removed lazily on key reuse; add a scheduled cleanup/retention job.
- Refresh-token logout does not immediately revoke already-issued access JWTs; they remain valid until expiry.
- Add edge/distributed rate limiting, TLS, managed secrets, least-privilege DB roles, backups/PITR, monitoring, alerting and independent security review before internet exposure.
- Enforce append-only ledger semantics with database permissions/triggers and add reconciliation automation before production use.
- Provision admin access only through a controlled operator process; no public admin-registration endpoint exists.

See [architecture](docs/architecture.md), [security notes](docs/security.md), [API documentation](docs/api-documentation.md), [database design](docs/database-design.md) and [performance results](docs/performance-results.md).

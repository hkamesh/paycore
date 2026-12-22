# PayCore

**Secure Payment & Transaction Processing Platform** — a portfolio-grade simulated wallet and ledger backend using Java 21, Spring Boot 3.5, PostgreSQL and Flyway.

> This is an engineering demonstration, not a bank, licensed payment service provider, or production payment network. Do not use real customer funds or sensitive financial data.

## Backend capabilities implemented in this delivery

- Registration, login, logout and refresh-token rotation.
- Argon2id password hashing.
- Signed short-lived JWT access tokens and hashed refresh-token storage.
- Stateless authentication, explicit authorization and admin role protection.
- Wallet creation, listing and owner-only lookup.
- Wallet-to-wallet transfer with PostgreSQL row locks and deterministic lock ordering.
- Atomic wallet balance updates, transfer record and paired debit/credit ledger entries.
- Idempotency key reservation, request fingerprint validation and completed response replay.
- User transaction history and wallet ledger history with bounded pagination.
- Admin user, transfer and audit-log views.
- Flyway migrations, PostgreSQL constraints, structured API errors and health endpoint.

## Requirements

- JDK 21
- Apache Maven 3.9+
- PostgreSQL 17 (Docker Compose configuration included; Docker Desktop is optional if PostgreSQL is installed locally)

Verify:
```powershell
java -version
mvn -version
```

## Configure local environment

Copy `.env.example` to `.env` and replace the local passwords and JWT secret. For PowerShell, set variables in the current terminal (PowerShell does not automatically load `.env`):
```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "5432"
$env:DB_NAME = "paycore"
$env:DB_USERNAME = "paycore_app"
$env:DB_PASSWORD = "your-local-db-password"
$env:JWT_SECRET = "replace-with-a-random-secret-at-least-32-bytes-long"
```

Create a PostgreSQL database and user matching those settings, or install Docker Desktop and run:
```powershell
Copy-Item .env.example .env
# Edit .env before starting the database
 docker compose up -d postgres
```

Build, test and run:
```powershell
mvn clean verify
mvn spring-boot:run
```

Health check:
```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

## API quick start

### Register
```http
POST /api/v1/auth/register
Content-Type: application/json
{"email":"alice@example.com","password":"correct-horse-battery-42"}
```

### Login
```http
POST /api/v1/auth/login
Content-Type: application/json
{"email":"alice@example.com","password":"correct-horse-battery-42"}
```

Save the returned `accessToken` and `refreshToken` securely. Use `Authorization: Bearer <accessToken>` for authenticated endpoints.

### Create wallets
```http
POST /api/v1/wallets
Authorization: Bearer <accessToken>
Content-Type: application/json
{"currency":"INR"}
```

Create a second user and wallet to test transfers. The system intentionally has no public API for minting funds. For a local demo, seed balances directly in a disposable development database using SQL; never add an unauthenticated production top-up endpoint.

### Transfer
```http
POST /api/v1/transfers
Authorization: Bearer <accessToken>
Idempotency-Key: 6b9b3e2a-unique-client-operation-id
Content-Type: application/json
{"sourceWalletId":"<source-wallet-uuid>","destinationWalletId":"<destination-wallet-uuid>","amount":125.50,"reference":"invoice-1001"}
```

The authenticated user must own the source wallet. Source and destination currencies must match. The same idempotency key and same request returns the original response; reusing the key with a different request returns HTTP 409.

## API endpoints

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/v1/auth/register` | Public |
| POST | `/api/v1/auth/login` | Public |
| POST | `/api/v1/auth/refresh` | Public, refresh token required |
| POST | `/api/v1/auth/logout` | Public, refresh token required |
| GET/POST | `/api/v1/wallets` | Authenticated |
| GET | `/api/v1/wallets/{walletId}` | Owner only |
| POST | `/api/v1/transfers` | Authenticated, source owner |
| GET | `/api/v1/transfers/{transferId}` | Sender or recipient |
| GET | `/api/v1/transactions` | Authenticated user |
| GET | `/api/v1/wallets/{walletId}/ledger` | Wallet owner |
| GET | `/api/v1/admin/users` | Admin |
| GET | `/api/v1/admin/transfers` | Admin |
| GET | `/api/v1/admin/audit-logs` | Admin |

## Important engineering notes / remaining hardening

- Initial admin provisioning is intentionally not exposed as a public API. Add an operator-controlled bootstrap procedure before deploying any admin environment.
- Wallet funding, withdrawals, external payment rails, refunds and chargebacks are out of scope; this is a simulated internal ledger.
- Idempotency keys are reusable after their 24-hour expiry; expired records are removed lazily when the same owner/key pair is next used. A background cleanup/retention job is still needed for storage hygiene.
- Refresh tokens are rotated and stored as SHA-256 hashes; access tokens remain valid until expiry after logout. Add token-version/revocation checks if immediate access-token revocation is required.
- Configure rate limiting at the edge or with a distributed limiter before internet exposure.
- Configure TLS, secrets manager, database least-privilege roles, backups/PITR, alerting, audit retention and independent security review before any real deployment.
- A true append-only ledger should be enforced with database permissions/triggers in a hardened deployment; the current application does not expose ledger mutation endpoints.
- Load tests and benchmark results must be measured and recorded; no performance claims are made here.

## Build status

This delivery contains the backend implementation source, schema migrations, integration tests and a GitHub Actions Maven verification workflow. The source has not yet been compiled or executed in this delivery environment because Maven and Docker are unavailable here. Run `mvn clean verify` with JDK 21, Maven 3.9+ and Docker available; check the GitHub Actions run for the authoritative CI result. No passing-test count or performance benchmark is claimed until a run produces evidence.

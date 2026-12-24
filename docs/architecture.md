# PayCore Architecture

## Style
A modular monolith: one Spring Boot deployable, explicit domain packages, one PostgreSQL system of record. This keeps wallet transfers inside a single ACID transaction and avoids premature distributed transaction complexity.

## Request flow
HTTP -> Spring Security JWT filter -> controller validation -> application service -> JDBC repository operations -> PostgreSQL -> response.

## Transfer flow
1. Authenticate principal and validate request/idempotency key.
2. Insert idempotency reservation using `ON CONFLICT DO NOTHING`.
3. On replay, compare request hash and return stored response only for the same request.
4. Lock both wallet rows ordered by UUID (`SELECT ... FOR UPDATE`) to prevent opposing-transfer deadlocks.
5. Verify source ownership, active status, matching currency and sufficient funds.
6. Update both balances, insert transfer and paired ledger entries, insert audit event, and store idempotent response in one transaction.
7. Commit once; any exception rolls the entire transaction back.

## Consistency
Money uses Java `BigDecimal` and PostgreSQL `NUMERIC(19,4)`. Wallet rows are transactionally maintained account balances; ledger postings are the accounting record. Each completed transfer produces one debit and one credit of equal amount/currency. A reconciliation job and database-level append-only enforcement are future hardening items.

## Security
Argon2id password hashes, HMAC-signed JWT access tokens, refresh tokens stored as SHA-256 hashes with rotation, stateless security, owner checks in service queries, admin method authorization, and deny-by-default routes.

## Important limitations
No external processor, card data, real-money funding, payouts, PCI scope, regulated banking functionality or production certification. Before internet deployment add edge rate limiting, token revocation strategy, admin bootstrap, database privilege separation, secret management, TLS, backups/PITR, alerting and external security review.

# Changelog

## 0.2.0-SNAPSHOT — Backend implementation pass

- Added Argon2id password hashing, JWT access tokens and rotating opaque refresh tokens.
- Added registration, login, refresh and logout endpoints.
- Added wallet creation, listing and owner-only lookup.
- Added transactional wallet transfers using deterministic `SELECT ... FOR UPDATE` locking.
- Added request-fingerprint idempotency and replay of completed responses.
- Added paired debit/credit ledger entries and transfer audit records.
- Added user transaction history, wallet ledger history and admin read APIs.
- Added Flyway migration for refresh token persistence and indexes.
- Added PostgreSQL Testcontainers tests for ledger balance, idempotency, insufficient funds, ownership and concurrent transfers.
- Added API container to Docker Compose and GitHub Actions CI workflow.

Build and runtime verification remain pending on a machine with Maven and PostgreSQL/Docker available.

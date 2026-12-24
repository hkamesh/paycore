# Database Design — Foundation

All primary keys are UUIDs. Timestamps use `TIMESTAMPTZ` and are interpreted in UTC. Money uses `NUMERIC(19,4)` so arithmetic is decimal-safe and supports currencies with differing minor-unit conventions; currency-specific scale validation will be added in the domain layer.

## Tables
- `app_users`: identity, password hash, role and account state.
- `wallets`: owner, currency, available balance, state and optimistic version.
- `transfers`: transfer lifecycle and source/destination.
- `ledger_entries`: debit/credit postings for transfers.
- `idempotency_records`: request fingerprint and replay response.
- `audit_logs`: actor, action, entity, outcome and correlation metadata.

## Important constraints
- Unique normalized email (normalization is enforced in the application before insert; a future migration may add a functional index).
- One wallet per user and currency in this initial model.
- Non-negative wallet balance.
- Positive transfer and ledger amounts.
- Distinct source and destination wallets.
- Unique idempotency key per owner.
- Explicit enumerated state checks.

## Important implementation note
The initial schema is a foundation, not the final accounting model. Before enabling transfers, we will define ledger account semantics, currency scale rules, reversal/compensation behavior, idempotency retention, and reconciliation invariants. A ledger is not made immutable merely by naming it immutable; database privileges and application paths must enforce append-only behavior.

# Architecture Decision Records

## ADR-001: Modular monolith first
**Status:** Accepted

We will deploy one Spring Boot application with clear domain packages. This keeps financial transaction boundaries inside one database transaction and avoids premature microservices.

## ADR-002: PostgreSQL as the system of record
**Status:** Accepted

PostgreSQL provides ACID transactions, constraints, row-level locks and durable relational storage.

## ADR-003: Decimal money representation
**Status:** Accepted

Use Java `BigDecimal` and PostgreSQL `NUMERIC`; never use `float` or `double` for money.

## ADR-004: Flyway owns schema changes
**Status:** Accepted

Schema changes are versioned SQL migrations. Hibernate uses `ddl-auto=validate`, never `create` or `update` outside disposable experiments.

## ADR-005: Health endpoint is the only public application route in Stage 1
**Status:** Accepted

All not-yet-implemented API routes are denied by default. Stage 2 will introduce explicit authentication and authorization policies.

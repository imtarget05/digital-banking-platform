# Decisions

- PostgreSQL provides row locks, constraints and durable balances.
- Transfer and ledger writes share one transaction.
- Account locks are acquired in sorted identifier order.
- Locked account entities are refreshed after lock acquisition to avoid stale managed balances when waiting on a PostgreSQL row lock.
- PostgreSQL transaction-scoped advisory locks serialize idempotency key reuse even when duplicate requests target different accounts.
- Amounts use `BigDecimal` and PostgreSQL `numeric(19,2)`.
- Testcontainers supplies isolated PostgreSQL for acceptance tests when Docker is available.

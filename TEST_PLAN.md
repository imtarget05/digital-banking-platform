# Test plan

## Current local acceptance

`mvn verify` runs the full PostgreSQL-backed suite against the configured `DATABASE_URL`; current evidence is recorded in `TEST_REPORT.md`. Preserve tests for verified JWT issuer/audience and roles, owner checks, request identity spoofing, transfer history pagination, audit atomicity, configured limits, admin reconciliation, amount bounds, idempotency, row-lock concurrency, rollback and balance/ledger conservation.

## Before cloud acceptance

- Validate the actual Entra/OIDC issuer, audience and roles claim mapping with a non-production tenant.
- Add denial/security event audit policy without logging bearer tokens or sensitive payloads.
- Verify production-approved per-transfer/daily limits, UTC reset semantics and handling across time zones.
- Add Testcontainers or isolated ephemeral PostgreSQL for hosted CI; never replace PostgreSQL concurrency checks with H2/mocks.
- Run image/API health, transaction, restart/persistence and Trivy scans in hosted CI.
- Test migration upgrade/rollback strategy, backup restore, reconciliation, load and recovery using synthetic data.

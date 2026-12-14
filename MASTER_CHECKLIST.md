# Banking implementation checklist

Current status: Banking security/business baseline, local AWS Emulator adapters, transactional outbox, and SQS consumer are implemented and locally tested. Azure Event Hubs adapter is implemented but not live-tested. Hosted CI and cloud/operational acceptance remain outstanding.

- [x] Local Git branch is `agent/banking`; initial worktree HEAD verified as `4420cfcad0c6e10d9e3a5f1ef3e6508b55d4740a`
- [x] Java 21 / Maven build uses shared `/tmp/m2-deps` cache
- [x] Flyway V1, V2, V3 migrations applied to PostgreSQL 16.16 at localhost:5434
- [x] Existing Banking regression tests retained; 15 PostgreSQL tests pass
- [x] OIDC JWT resource-server validation checks issuer, audience, signature, expiry and nbf
- [x] Synthetic locally signed JWT test tokens; no request-body `customerId` is treated as identity
- [x] CUSTOMER/ADMIN role gates; owner checks on accounts, source transfers and paginated history
- [x] Idempotent replay ownership is checked before querying/returning prior transfer
- [x] Transfer history and recipient transaction lookup
- [x] Persistent PostgreSQL audit for successful account/business actions; transfer audit shares transaction
- [x] Configurable per-transfer and UTC-day cumulative transfer limits
- [x] Authorized ADMIN reconciliation endpoint calls `LedgerReconciliationService`
- [x] Sorted row locks refresh managed account entities after waiting, avoiding stale balance writes
- [x] PostgreSQL advisory transaction lock serializes idempotency-key reuse across disjoint accounts
- [x] Transactional outbox writes in the transfer database transaction; publisher claims rows with `FOR UPDATE SKIP LOCKED`
- [x] SQS emulator event publication, persistent duplicate-consumer guard, and notification audit
- [x] Bounded outbox retry to durable DEAD state; failed notification remains unacknowledged for retry
- [x] Azure Event Hubs producer adapter using DefaultAzureCredential, behind explicit opt-in
- [x] `mvn verify -Daws.emulator.integration=true`: 19 tests, 0 failures/errors/skips
- [ ] Emulator SQS DLQ redrive not validated; poison message did not move to DLQ in v1.0.1192
- [ ] Azure Event Hubs send/receive not cloud-tested; no Azure identity or namespace was supplied
- [x] `application-azure.properties` smoke: 15 PostgreSQL acceptance tests pass with event publishing opt-in disabled; no cloud identity used
- [ ] Production OIDC tenant/issuer/audience/roles mapping not configured or tested
- [ ] Approved business transfer thresholds unavailable; see `BLOCKERS.md`
- [ ] Denied/unauthenticated security attempts are not persisted in the audit log
- [ ] Hosted CI, Docker image build, cloud deployment, backup/restore and load testing not accepted

## Not part of this task

No AI or automated decision-making is used in money movement. No cloud resources were created and no push was made. The local AWS Emulator Terraform apply/idempotency/destroy evidence is recorded separately in `AWS_EMULATOR_TEST_REPORT.md`; no AWS Cloud apply occurred.

## Sprint 3 status

- [x] Caller-scoped idempotency schema and request lookups; existing rows backfilled to source-account owner.
- [x] Outbox publisher lease claim/recovery using PostgreSQL and `SKIP LOCKED`; at-least-once delivery remains, with consumer event-ID dedupe.
- [x] React/TypeScript/Tailwind Banking dashboard source: token entry in memory, account lookup/opening, internal transfer, history pagination and ADMIN reconciliation.
- [x] Banking UI production build — `npm ci && npm run build` passes; authenticated browser/API E2E remains unrun.
- [x] Maven regression after V4/V5 and UTC date-range update — `mvn verify` passes on Java 21/PostgreSQL 16; five optional AWS Emulator integration tests are skipped by default.
- [ ] Production OIDC integration, hosted CI, Azure/Cloudflare deployment, load, recovery and cost exercises — NOT TESTED.

Banking UI does not store or cache bearer tokens or balances. The API has no login endpoint; users must provide a token from a configured identity provider. Ledger and balances remain in PostgreSQL.

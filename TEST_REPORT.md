# Current clone verification — 2026-12-14

- `mvn verify` with Java 21 and PostgreSQL 16.16: **BUILD SUCCESS** when explicit `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` are supplied. Banking acceptance: 19 passed; AWS Emulator integration class: 5 skipped because the optional emulator profile was not enabled.
- Banking frontend: `npm ci && npm run build` — **PASS** (TypeScript and Vite production build).
- Docker Compose API image and startup: **PASS**; `GET http://localhost:8084/api/health` returned `status=ok`, `database=ok`.
- The concurrent idempotency regression now uses one caller and distinct payloads, matching caller-scoped key semantics and the one-account-per-customer schema.
- Hosted CI, browser E2E, production OIDC, live AWS/Azure services, approved transfer limits, backup/restore and load tests remain unverified.
- Clean verification command: `DATABASE_URL=jdbc:postgresql://localhost:5434/banking DATABASE_USER=banking DATABASE_PASSWORD=banking env JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home PATH=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home/bin:$PATH mvn --batch-mode clean verify`.

# Sprint 2 Banking test report

## Evidence

- **Result:** `mvn verify -Daws.emulator.integration=true` — BUILD SUCCESS; 19 tests, 0 failures, 0 errors, 0 skipped.
- **Command:** `mvn --settings /tmp/maven-settings-proxy.xml -Dmaven.repo.local=/tmp/m2-deps --batch-mode verify -Daws.emulator.integration=true`
- **Database:** PostgreSQL 16.16 at `jdbc:postgresql://localhost:5434/banking`; Flyway validated and applied V3 transactional outbox migration. AWS integration profile used the loopback AWS Emulator 1.0.1192, fake STS account `000000000000`, generated local credentials and its CA certificate.
- **JDK/Maven:** Temurin 21.0.13.1 at `/tmp/temurin21`; Maven 3.9.9 at `/tmp/apache-maven-3.9.9`.
- **Test identities:** synthetic subjects with locally signed HS256 JWTs, verified using the same explicit test-only secret, issuer and audience. No production token/key is present.
- **Database password:** application configuration requires `DATABASE_PASSWORD`; Compose and CI provide synthetic values for their isolated PostgreSQL instances.
- The forced database trigger test intentionally emits a PostgreSQL error in application logs; the test verifies transaction rollback and still passes.

## Cases covered

| Area | Result | Test evidence |
|---|---|---|
| Health/database readiness | PASS | `healthIncludesDatabaseReadiness` |
| Anonymous access rejected | PASS | `unauthenticatedRequestsAreRejectedAndAccountOwnerComesFromToken` |
| Tampered token signature rejected; subject claim required by validator | PASS | Same test; tampered JWT receives 401 |
| Request-supplied `customerId` ignored; ownership from JWT subject | PASS | Same test; spoofed body value differs from returned owner |
| Unknown role denied; admin-only reconciliation | PASS | Same test and `onlyAdminCanRunReconciliationAndTransferLimitIsConfigurable` |
| Customer account access and source-transfer ownership | PASS | `customersCannotReadOrTransferFromAnotherCustomersAccount` |
| Idempotency replay does not disclose another owner’s transfer | PASS | Same ownership test; non-owner receives 404 |
| Paginated history, inbound transfer access and persistent audit | PASS | `transactionHistoryIsOwnedPaginatedAndAudited` |
| Configurable per-transfer and daily limits | PASS | `onlyAdminCanRunReconciliationAndTransferLimitIsConfigurable` with explicit test limits |
| Authorized read-only reconciliation detects an altered ledger | PASS | `ledgerReconciliationFindsMissingBalanceInvariant` and admin endpoint test |
| Successful transfer, double entry, conserved balances, same-key retry | PASS | `successfulTransferIsBalancedAndRetryDoesNotDebitAgain` |
| Mismatched idempotency payload rejected | PASS | `idempotencyKeyWithDifferentPayloadConflicts` |
| Insufficient funds, zero/negative amount rejected | PASS | `insufficientFundsAndInvalidAmountsAreRejected` |
| Concurrent overdraw protection | PASS | `simultaneousTransfersCannotOverdraw` |
| Concurrent same-key retry is applied once | PASS | `concurrentRetryWithSameKeyCreatesOnlyOneTransfer` |
| Same key across disjoint source accounts has one outcome | PASS | `sameIdempotencyKeyAcrossDifferentSourceAccountsHasOneOutcome`; PostgreSQL advisory transaction lock, exactly one transfer persisted |
| Transfer + ledger + audit rollback on database failure | PASS | `databaseFailureRollsBackBalanceAndTransfer` |
| Self-transfer rejected | PASS | `sameAccountTransferIsRejected` |
| Opposite-direction transfer locks, no deadlock, conserved total | PASS | `simultaneousReverseTransfersCompleteWithoutDeadlock`; refresh-after-lock fix verified |
| Transfer, double-entry ledger, audit and outbox commit atomically | PASS | `completedTransferUsesTransactionalOutboxAndConsumerDeduplicates`; PostgreSQL transfer and two ledger rows are present with a pending outbox row before publish |
| Outbox publisher sends transfer event to SQS emulator | LOCAL_EMULATOR_VALIDATED | Same integration test publishes the durable event and observes `PUBLISHED`; event body and type/ID attributes are checked |
| Duplicate event consumer idempotency and persistent audit | PASS | Same test redelivers the event; one `processed_events` row and one consumer audit action remain |
| Outbox retry exhaustion | PASS | `outboxRetriesAreBoundedWhenQueueIsUnavailable`; five failed SQS sends progress the outbox event to `DEAD`, while balances and ledger remain unchanged |
| Consumer failure leaves SQS message unacknowledged | LOCAL_EMULATOR_VALIDATED | `failedNotificationProcessingDoesNotAcknowledgeTheQueueMessage`; after a visibility timeout the poison message is receivable again |
| Azure Event Hubs publisher compilation | IMPLEMENTED | SDK 5.22.1 adapter uses `DefaultAzureCredential` and is gated by explicit Azure profile plus `AZURE_EVENTS_ENABLED=true` |

## Limits and blockers

- `/workspace/research/business-domain-analysis.md` was not present. Transfer limits are configuration-driven; current runtime defaults equal the PostgreSQL `numeric(19,2)` ceiling and are not approved business thresholds. **BLOCKED for deployment** until policy values are supplied.
- Azure Event Hubs adapter is source-implemented and Maven-compiled, but a live Azure namespace/Entra send has not been tested. **NOT_TESTED**; no Azure credentials or resources were used.
- AWS Emulator DLQ redrive was attempted, but the poison message did not appear in the configured DLQ. **BLOCKED** for emulator v1.0.1192; no redrive support claim is made. The SQS consumer leaves failures unacknowledged and outbox events reach a durable `DEAD` state after five attempts.
- Production OIDC issuer, audience, roles claim and identity-provider configuration are not connected or cloud-tested. **NOT TESTED** outside local HS256 test decoder.
- Audit persists successful authenticated business actions in PostgreSQL. Denied/unauthenticated attempts are not persistently logged. **NOT IMPLEMENTED**.
- Hosted CI, Docker image build, Cloud deployment, backup/restore and operational load tests remain **NOT TESTED**. AWS Emulator test evidence is local only.
# Sprint 3 — backend recovery and frontend

- Baseline (reported before this sprint): 19/19 AWS Emulator integration tests; Azure profile 15/15 with Event Hubs disabled. Emulator version remains 1.0.1192. These were not rerun on the final Sprint 3 tree.
- Backend changes in commit `c58e803`: caller-scoped idempotency, V4 caller-key migration, leased outbox claims/recovery (V5), bounded retry, and new regression cases for caller reuse, UTC-day boundary, and expired lease.
- Isolated PostgreSQL 16 migration check for V4/V5: **PASS**, executed by Banking agent on disposable port 55432; shared PostgreSQL 5434 was not touched.
- On this checkout, `mvn verify` with Java 21 and PostgreSQL 16.16: **BUILD SUCCESS**, 19 acceptance tests passed; 5 optional AWS Emulator tests skipped because the integration profile was disabled. This verifies the final checkout independently of the earlier emulator run.
- Banking React/TypeScript/Tailwind UI: `npm ci && npm run build` — **PASS**. Browser E2E against the API remains unrun.
- AWS Emulator remains local-only. Terraform S3 Control call hang and DLQ redrive limitation from v1.0.1192 remain documented; no AWS Cloud validation.
- Azure Event Hubs producer remains disabled by default and not cloud-tested. No Azure/Cloudflare deployment or hosted CI.

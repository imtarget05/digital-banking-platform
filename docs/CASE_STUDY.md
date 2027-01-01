# Money Conservation across Concurrent Transfers

## Problem

Retries and simultaneous transfers can otherwise double-debit an account,
spend a stale balance, or persist an unbalanced ledger. A successful transfer
must preserve total value and record the account balance changes, two
opposite-signed ledger entries, audit row, and notification intent atomically.

This repository is a local engineering case study with synthetic accounts and
amounts. It does not process real funds or connect to a real banking network.

## Architecture and decision

```mermaid
sequenceDiagram
    participant Client
    participant API as BankingController
    participant PG as PostgreSQL
    participant Outbox as Notification outbox
    Client->>API: transfer + Idempotency-Key + authenticated subject
    API->>PG: transaction-scoped lock for caller/key
    API->>PG: replay same payload or reject changed payload
    API->>PG: lock accounts in sorted ID order, refresh balances
    API->>PG: debit + credit + transfer + 2 ledger entries
    API->>Outbox: persist notification intent in same transaction
    API->>PG: persist audit row and commit
    PG-->>Client: completed transfer response
```

PostgreSQL is the authority for concurrency and persistence. The controller
uses a caller-scoped advisory transaction lock for idempotency-key reuse,
locks both accounts in sorted identifier order, refreshes the locked entities,
and commits the transfer with its ledger/audit/outbox writes. Money is
`BigDecimal`; authentication subject, not a body-supplied customer identifier,
determines account ownership.

Reconciliation is a read-only query over transfer and ledger rows. It checks
entry count, debit/credit signs, total zero-sum, and each account's expected
side. A detected difference is surfaced for review; the reconciliation path
does not repair or mutate the ledger.

## Invariants and failure behavior

- Same caller/key and same payload returns the existing transfer without a
  second debit.
- Same caller/key and different payload returns conflict.
- Different callers have separate idempotency namespaces.
- Competing debits cannot overdraw a shared source account.
- Reverse-direction transfers use consistent lock order and preserve the
  combined balance.
- A database failure while inserting ledger entries rolls back the transfer,
  balances, audit, and outbox together.
- The notification outbox is not part of the balance invariant after commit;
  notifications are idempotent and cannot change balances.

## Experiment and evidence

Fresh command (2027-01-01):

```text
./mvnw --batch-mode clean verify
```

Environment: Java 21.0.13.1, Maven Wrapper 3.9.9, disposable PostgreSQL
16-alpine at `localhost:55439` with no persistent volume, and synthetic local
JWT issuer/audience. The database container was stopped after verification.

Result:

```text
BankingAcceptanceTest: Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
AwsEmulatorAdapterIntegrationTest: Tests run: 5, Failures: 0, Errors: 0, Skipped: 5
Tests run: 24, Failures: 0, Errors: 0, Skipped: 5
BUILD SUCCESS
```

The acceptance tests include `successfulTransferIsBalancedAndRetryDoesNotDebitAgain`,
`idempotencyKeyWithDifferentPayloadConflicts`,
`concurrentRetryWithSameKeyCreatesOnlyOneTransfer`,
`concurrentDifferentPayloadsWithSameIdempotencyKeyHaveOneOutcome`,
`simultaneousTransfersCannotOverdraw`,
`simultaneousReverseTransfersCompleteWithoutDeadlock`,
`databaseFailureRollsBackBalanceAndTransfer`, and
`ledgerReconciliationFindsMissingBalanceInvariant`. The rollback test emits an
expected PostgreSQL error from its deliberate trigger; the test verifies the
HTTP failure and unchanged balances/records.

The wrapper initially failed because it did not set
`maven.multiModuleProjectDirectory`. Adding that standard project-root
property fixed the documented entry point. `./mvnw --version` then reported
Maven 3.9.9 on Java 21, and the full verification above passed.

See the [captured output excerpt](evidence/2027-01-01-ledger-verification.md)
for command and test summaries. The full test report also records the 5
optional emulator tests as skipped, not passed.

## Source-to-proof

- `src/main/java/dev/tan/banking/BankingController.java`: transfer
  transaction, caller-key serialization, account lock order, refresh,
  balance updates, double-entry rows, and outbox/audit writes.
- `src/main/java/dev/tan/banking/LedgerReconciliationService.java`:
  read-only anomaly detection.
- `src/test/java/dev/tan/banking/BankingAcceptanceTest.java`: HTTP-level
  PostgreSQL acceptance tests listed above.
- `mvnw`: Maven wrapper invocation with the project root supplied to Maven.

## Limitations, attribution, and next step

The transfer implementation and acceptance suite existed at the base revision
`fdec6f45179698d80deb4c218dff475654e4ede1`. This checkpoint fixes the broken
Maven wrapper and adds the evidence package; those changes were AI-assisted.
No new dependency, model, customer data, or upstream source was added.

The 5 AWS Emulator tests were skipped. Production OIDC, approved transfer
limits, actual AWS/Azure delivery, backup/restore, load, and browser E2E are
not established. The repo's blocker notes correctly keep deployment gated
until transfer-limit policy and identity-provider configuration are approved.
Next, review whether a transaction-boundary process-crash test is needed; do
not infer cloud durability from the local database rollback test.

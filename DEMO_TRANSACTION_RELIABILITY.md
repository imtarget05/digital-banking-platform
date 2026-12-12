# Banking — Transaction Reliability Demo

## Objective
Prove money movement is safe under retries and failures: no double debit, double-entry ledger stays balanced, and every action has an audit trail. Evidence: idempotency replay + injected failure + audit log.

## What the code guarantees
- ACID: balance update + transfer + two ledger entries + audit event + outbox in one PostgreSQL transaction.
- Idempotency: `Idempotency-Key` header + PostgreSQL advisory lock → same key applied once, even across disjoint accounts and concurrent retries; mismatched payload rejected.
- Double-entry ledger: every transfer writes exactly two balanced ledger entries (Dr/Cr); `LedgerReconciliationService` verifies the balance invariant.
- Concurrency: account rows locked in stable ID order; entities refreshed after lock acquisition; reverse transfers complete without deadlock.
- Rollback: forced DB write failure rolls back balances, transfer, ledger, and outbox atomically.
- Audit: successful authenticated business actions persist an audit event keyed by JWT `sub` (never request `customerId`).

## Demo steps (evidence to capture)

### 1. Idempotent retry — no double debit
```sh
curl -H "Idempotency-Key: demo-transfer-1" -d '{"sourceAccountId":"A","destinationAccountId":"B","amount":25.00}' /api/transfers   # 200, debits 25
curl -H "Idempotency-Key: demo-transfer-1" -d '{"sourceAccountId":"A","destinationAccountId":"B","amount":25.00}' /api/transfers   # 200, no second debit
curl -H "Idempotency-Key: demo-transfer-1" -d '{"sourceAccountId":"A","destinationAccountId":"B","amount":99.00}' /api/transfers   # 409, payload mismatch
```
Expected: source balance debited exactly once; ledger has one Dr/Cr pair.

### 2. Failure mid-processing — rollback
Trigger a database write failure during a transfer (e.g., constraint trigger).
Expected: HTTP 500; balances and ledger unchanged; outbox event NOT published; no partial money movement.

### 3. Concurrent overdraw protection
Two concurrent transfers from the same account exceeding balance.
Expected: exactly one succeeds; total balance conserved; no negative balance.

### 4. Audit log
```sh
GET /api/audit   # admin
```
Expected: every transfer/reconciliation recorded with actor from JWT `sub`, action, entity, timestamp; unauthenticated attempts not persisted.

## Test evidence (committed)
`src/test/java/dev/tan/banking/BankingAcceptanceTest.java` covers:
- `successfulTransferIsBalancedAndRetryDoesNotDebitAgain`
- `idempotencyKeyWithDifferentPayloadConflicts`
- `simultaneousTransfersCannotOverdraw`
- `concurrentRetryWithSameKeyCreatesOnlyOneTransfer`
- `databaseFailureRollsBackBalanceAndTransfer`
- `ledgerReconciliationFindsMissingBalanceInvariant`

Run: `./mvnw verify` (PostgreSQL at localhost:5434).

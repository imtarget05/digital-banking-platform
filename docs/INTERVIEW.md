# Interview guide: conserving ledger value under retries and concurrency

## One-minute explanation

The transfer endpoint treats PostgreSQL as the source of truth. It serializes
idempotency-key use per authenticated caller, rejects a changed payload, then
locks the two accounts in deterministic ID order and refreshes the locked
balances. One transaction updates both balances and persists the transfer,
two balanced ledger entries, audit row, and notification outbox event. A
read-only reconciliation query detects missing or unbalanced ledger entries
without silently repairing them.

## Likely questions

1. **Why a unique idempotency key is not enough by itself?**  
   A unique constraint prevents duplicate rows, but the API also needs defined
   replay semantics and must compare the original payload. This implementation
   scopes keys to the authenticated caller and rejects mismatched payloads.

2. **How do simultaneous transfers avoid lost updates and deadlocks?**  
   It takes pessimistic locks on account IDs in sorted order and refreshes
   balances after acquiring them. The integration suite races competing
   debits and opposite-direction transfers against PostgreSQL.

3. **What does double-entry conservation mean here?**  
   Each completed transfer writes one negative source entry and one positive
   destination entry of equal magnitude. Their sum is zero; account balances
   are updated in the same transaction.

4. **How did you prove the rollback boundary?**  
   A test-only PostgreSQL trigger rejects a ledger insert. The API returns a
   server error and the test checks balances, transfer/outbox rows, and audit
   state remain unchanged.

5. **What is reconciliation for, and why is it read-only?**  
   It compares persisted transfer intent with ledger shape and amounts.
   Automatically correcting discrepancies could conceal the original
   integrity failure; anomalies are reported for a human investigation.

6. **What is not proven?**  
   Five optional AWS Emulator tests were skipped. No production OIDC,
   real money, external bank, deployed cloud, high-load, or browser end-to-end
   test is claimed.

## Contribution boundary

At base SHA `fdec6f45179698d80deb4c218dff475654e4ede1`, the transfer logic and
19-test acceptance suite already existed. This checkpoint fixes the Maven
wrapper's missing project-root property and adds test evidence and interview
documentation; those changes were AI-assisted.

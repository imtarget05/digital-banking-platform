# Digital Banking Platform

Use Java 21 and Maven Wrapper. Money must remain `BigDecimal`. PostgreSQL/Flyway define persistence. Keep balance, transfer and ledger writes in one transaction. Lock account rows in stable ID order. A reused idempotency key with changed payload must fail.

Customer identity comes only from validated JWT `sub`; never use request `customerId` as authority. Preserve row locking and refresh locked entities after lock acquisition. OIDC `iss` and `aud` are required. HS256 is test/local only. Configure transfer limits from approved policy. Never add AI decision-making to transfers. Use synthetic test identities and PostgreSQL-backed acceptance tests.

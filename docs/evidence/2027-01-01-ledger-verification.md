# Ledger verification output excerpt — 2027-01-01

Command run from the repository root:

```text
./mvnw --batch-mode clean verify
```

Environment was Java 21.0.13.1 / Maven Wrapper 3.9.9 and a fresh disposable
PostgreSQL 16-alpine container at `localhost:55439`. Database credentials,
OIDC values, and JWT signing key were local synthetic test configuration; no
production identity or credential was used. The disposable container was
stopped after the run.

Relevant Maven output:

```text
[INFO] Tests run: 19, Failures: 0, Errors: 0, Skipped: 0 -- in dev.tan.banking.BankingAcceptanceTest
[WARNING] Tests run: 5, Failures: 0, Errors: 0, Skipped: 5 -- in dev.tan.banking.cloud.aws.AwsEmulatorAdapterIntegrationTest
[WARNING] Tests run: 24, Failures: 0, Errors: 0, Skipped: 5
[INFO] BUILD SUCCESS
```

The rollback acceptance test deliberately creates a PostgreSQL trigger that
raises `forced ledger failure`. Its application log is expected; the test
asserts the transfer failed and balance, transfer, outbox, and audit state
rolled back. The AWS Emulator integration class was skipped because the
optional emulator profile was not enabled.

# Ledger verification output excerpt — 2027-01-01

Latest exact-HEAD rerun:

- Repository: `https://github.com/imtarget05/digital-banking-platform`
- Branch: `feat/ledger-conservation-case`
- Tested SHA: `54595a719813ee4801271c14dc83a5af81e0d403`
- Java: 21 from `/opt/homebrew/opt/openjdk@21`
- Database: disposable PostgreSQL 16-alpine on port `55439`; stopped after run.

Command run from the repository root:

```text
DATABASE_URL=jdbc:postgresql://127.0.0.1:55439/banking \
DATABASE_USER=banking DATABASE_PASSWORD=s4-local-only \
./mvnw --batch-mode clean verify
```

Environment used a disposable PostgreSQL 16-alpine container at
`localhost:55439`. Database credentials, OIDC values, and JWT signing key were
local synthetic test configuration; no production identity or credential was
used. The disposable container was stopped after the run.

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

The acceptance suite also includes authorization checks:
`unauthenticatedRequestsAreRejectedAndAccountOwnerComesFromToken`,
`customersCannotReadOrTransferFromAnotherCustomersAccount`, and
`onlyAdminCanRunReconciliationAndTransferLimitIsConfigurable`. These are local
HTTP acceptance tests with synthetic JWT identities, not production OIDC
provider verification.

## Product gate follow-up

The repository emulator gate was invoked separately with
`scripts/test-banking-aws-emulator.sh`. It exited 23 before Maven:

```text
Missing emulator file: /Users/mainguyenbinhtan/.aws/emulator/9297/emulator_credentials
```

The local host also had no `aws-emulator` executable or generated
`~/.aws/emulator/9297/` credentials/config/CA. Therefore the five optional
AWS emulator acceptance checks remain an exact blocker, not a skipped pass.

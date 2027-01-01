# Handoff: digital-banking-platform ledger case

- Repository: https://github.com/imtarget05/digital-banking-platform
- Base SHA: `fdec6f45179698d80deb4c218dff475654e4ede1`
- Branch: `feat/ledger-conservation-case`
- Feature/evidence commit: `d338182d493de593b606f25f593bdad80d4860e7`
- Fresh full verification also ran at exact code SHA
  `54595a719813ee4801271c14dc83a5af81e0d403`; this documentation is a
  docs-only follow-on. Current final HEAD is
  `d9e0257ed976c31497ba3d11f596d5ec11d5fefd`. Feature branch was pushed;
  no PR, merge, or deployment.
- Case: synthetic transfer idempotency, concurrent account locking, ledger
  conservation, transactional rollback, and read-only reconciliation.

## Changed files

- `mvnw` — supply Maven's required `maven.multiModuleProjectDirectory`.
- `README.md` — current local test result and case-study links.
- `docs/CASE_STUDY.md`, `docs/INTERVIEW.md`, `docs/HANDOFF.md`.
- `docs/evidence/2027-01-01-ledger-verification.md`.

No transfer business logic or test implementation was changed; the existing
acceptance suite now runs through the documented wrapper entry point.

## Verification

- Before wrapper fix: `./mvnw --batch-mode clean verify` failed with
  `-Dmaven.multiModuleProjectDirectory system property is not set.`
- After fix: `./mvnw --version` — Maven 3.9.9, Java 21.0.13.1.
- After fix, exact-HEAD rerun: `./mvnw --batch-mode clean verify` — **BUILD
  SUCCESS** at `54595a719813ee4801271c14dc83a5af81e0d403`; 19 acceptance tests
  passed, 5 optional AWS Emulator tests skipped, 24 total, 0 failures,
  0 errors.
- Database: fresh disposable PostgreSQL 16-alpine on port 55439; removed after
  the test. Only synthetic identifiers and local HS256 test identities.
- The suite covers ledger conservation, concurrent transfer/idempotency,
  rollback, read-only reconciliation, unauthenticated rejection, owner
  isolation, and admin-only reconciliation.
- `git diff --check` — **PASS** on the prior evidence commit; repeat after
  documentation update.

The test intentionally logs a database failure caused by the rollback
injection; the acceptance assertion passes and confirms no partial transfer
state. The AWS Emulator tests were not run. No cloud, live payments, real
financial data, or paid service was used.

## Remaining limitations and next action

Approved transfer-limit policy and production OIDC configuration are still
required before any business deployment. Production cloud, external bank,
backup/restore, load, browser E2E, and AWS emulator behavior remain unverified.
Next run hosted CI on the review SHA and decide whether a PR should be opened;
do not treat the five skipped tests as evidence.

### Product gate: AWS emulator checks

The repository gate was exercised at
`1c39834186bc106f2108164cb3cfb9631a02870d`:

```text
scripts/test-banking-aws-emulator.sh
Missing emulator file: ~/.aws/emulator/9297/emulator_credentials
exit 23
```

The local `aws-emulator` binary was not found and
`~/.aws/emulator/9297/` did not exist. The five tests in
`AwsEmulatorAdapterIntegrationTest` are therefore documented as blocked,
not passed. They require the repository-supported loopback emulator,
generated credentials/config/CA at port 9297, and a disposable PostgreSQL
database. No AWS account, live money, or cloud service was used.

## Portfolio article

**Money Conservation across Concurrent Transfers** — compare serialized
idempotent writes and ordered locks with optimistic alternatives, then show
the concurrency, rollback, and read-only reconciliation evidence.

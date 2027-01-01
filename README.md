# Digital Banking Platform

Java 21 and Spring Boot API for synthetic internal accounts and transfers. A transfer updates both account balances, writes two balanced ledger entries and a persistent audit event in one PostgreSQL transaction. Idempotency keys prevent duplicate debits and reject payload mismatch. OIDC/JWT validation protects API access; customer ownership is derived from the validated token subject.

## Ledger reliability case

The latest local verification on 2027-01-01 ran
`./mvnw --batch-mode clean verify` with Java 21 and a fresh disposable PostgreSQL 16 container: **BUILD
SUCCESS**, 19 banking acceptance tests passed, and 5 optional AWS Emulator tests
were skipped. The acceptance suite exercises same-key replay/conflict,
concurrent debit and retry, opposite-direction transfers, rollback after an
injected ledger-write failure, and read-only reconciliation of a corrupted
ledger fixture. This is local synthetic evidence, not a financial or production
guarantee. See [the case study](docs/CASE_STUDY.md), [interview guide](docs/INTERVIEW.md),
and [handoff](docs/HANDOFF.md).

## Start

Copy `.env.example` to `.env`, generate `LOCAL_JWT_HS256_SECRET` with `openssl rand -base64 32`, then run `docker compose up --build`. Compose explicitly enables local HS256 for this isolated profile. API port is 8084 and PostgreSQL host port is 5434. Direct/deployed configuration uses OIDC/JWKS by default; set `OIDC_ISSUER_URI` and `OIDC_AUDIENCE`. Synthetic customers need a `CUSTOMER` role; reconciliation requires `ADMIN`. Set transfer limits from approved business policy through `TRANSFER_LIMIT_PER_TRANSFER` and `TRANSFER_LIMIT_DAILY`. Run tests with `./mvnw verify`.

Transfers persist both ledger entries, audit activity, and a transactional outbox event in PostgreSQL. The optional `aws-emulator` profile publishes notifications to a loopback AWS Emulator; the `azure` profile can opt in to Event Hubs with `AZURE_EVENTS_ENABLED=true` and a configured namespace using Entra credentials. The notification consumer is idempotent and never changes balances. Emulator DLQ redrive is not validated. All money and customer data are synthetic. Local Compose defaults to PostgreSQL at localhost:5434; the latest verification used an isolated ephemeral database at localhost:55439. See `TEST_REPORT.md`, `AWS_EMULATOR_TEST_REPORT.md`, and `BLOCKERS.md` before deployment.

## Web console

The React/TypeScript frontend is in `frontend/`. Run `npm ci && npm run dev`; set `VITE_API_BASE_URL` to the API origin (default `http://localhost:8084`). `CORS_ALLOWED_ORIGINS` configures allowed browser origins (default `http://localhost:5173`). The API does not issue access tokens: paste a token from the configured identity provider. The UI holds it in memory only and sends financial-data requests with `cache: no-store`. The frontend production build passes; authenticated browser/API E2E has not been run.

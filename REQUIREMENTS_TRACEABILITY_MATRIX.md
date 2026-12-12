# Requirements traceability — Sprint 3

| Requirement | Implementation | Evidence | Status |
|---|---|---|---|
| OIDC/JWT authentication, role gates, ownership | `SecurityConfig.java`, `BankingController.java` | baseline tests reported 19 PostgreSQL/AWS Emulator pass | PASS baseline; final rerun NOT TESTED |
| Idempotency scoped to authenticated caller | `Transfer.callerSubject`, V4 Flyway, controller key lookup | regression added in `BankingAcceptanceTest` | IMPLEMENTED; Maven test BLOCKED |
| Caller retry cannot disclose another transfer | owner check precedes key lookup | existing security test | PASS baseline |
| UTC daily transfer limit | UTC `[start,end)` query | boundary and future-date tests added | IMPLEMENTED; Maven test BLOCKED |
| Transactional Outbox lease/recovery | V5 migration and `OutboxPublisher` claim lease | isolated PostgreSQL migration check PASS; expired lease test added | IMPLEMENTED; full suite BLOCKED |
| Idempotent notification consumer | event ID uniqueness in PostgreSQL | baseline AWS Emulator tests reported pass | PASS baseline; final rerun NOT TESTED |
| Account dashboard, transfer, history/pagination, reconciliation UI | `frontend/src/App.tsx` calls current `/api/**` routes | no browser/API E2E; npm build BLOCKED | IMPLEMENTED; build BLOCKED |
| Token and financial-data caching | token in memory; fetch `cache: no-store` | source review | IMPLEMENTED |
| UI/API preflight | `SecurityConfig`, `CORS_ALLOWED_ORIGINS` | regression test added | IMPLEMENTED; Maven test BLOCKED |
| Azure Event Hubs | producer adapter, disabled unless explicitly configured | no Azure identity/namespace | IMPLEMENTED; live integration NOT TESTED |
| AWS Emulator | fixed v1.0.1192 local profile | historical report 19 tests, 6 Terraform resources | LOCAL_EMULATOR_VALIDATED baseline; final rerun NOT TESTED |
| Azure/Cloudflare deployment and hosted CI | no apply/remote run | no cloud provisioning | DOCUMENTED_ONLY / NOT TESTED |

# API contract

All `/api/**` routes except `GET /api/health` require a valid bearer JWT with configured issuer and audience. The token must carry `roles: ["CUSTOMER"]` or `roles: ["ADMIN"]`. OIDC issuer discovery/JWKS is used by default. Local HS256 requires the explicit `LOCAL_JWT_HS256_ENABLED=true` switch and is only for isolated development/testing.

Browser CORS origins are configured with `CORS_ALLOWED_ORIGINS` (comma-separated; local default `http://localhost:5173`). Credentialed browser cookies are disabled. CORS does not replace bearer authentication.

- `POST /api/accounts` (`CUSTOMER`) accepts opening balance and currency. `customerId` in request JSON is ignored; owner is the JWT subject.
- `GET /api/accounts/{id}` allows the owner or `ADMIN`; non-owner accounts return 404.
- `POST /api/transfers` (`CUSTOMER`) requires `Idempotency-Key`, source ID, destination ID and amount. Caller must own source account. Idempotency keys are scoped to the authenticated JWT subject; a retry by the same subject must use the same payload. Daily limits use UTC calendar days. Limits are configured with `TRANSFER_LIMIT_PER_TRANSFER` and `TRANSFER_LIMIT_DAILY`.
- `GET /api/accounts/{id}/transfers?page=0&size=20` gives a stable paginated history to owner or `ADMIN`; size is 1–100.
- `GET /api/transfers/{id}` allows a customer who owns either participating account or `ADMIN`.
- `GET /api/admin/reconciliation/unbalanced-transfers` (`ADMIN`) runs the read-only ledger reconciliation query and persists an audit event.
- `GET /api/health` checks database readiness and is unauthenticated.

Invalid inputs return 4xx. Missing/invalid credentials return 401; a role mismatch returns 403. Ownership failures return 404 to avoid disclosing account existence.

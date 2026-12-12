# Security design

Status: local implementation has JWT resource-server authentication, role authorization and account ownership checks. It is not production-hardened.

- Use synthetic data only. Never expose PostgreSQL or Kubernetes API publicly.
- Use Entra ID, AKS Workload Identity, Key Vault, private networking and least-privilege RBAC.
- Configure `OIDC_ISSUER_URI` and `OIDC_AUDIENCE` for the trusted identity provider. Local HS256 requires explicit `LOCAL_JWT_HS256_ENABLED=true` plus a local key; it defaults off and must never be enabled in deployment.
- Customer subject comes only from a signature-validated JWT. Never trust a body `customerId` for identity or ownership.
- Audit successful account reads/creation, transfer completion/replay, history reads and reconciliation. Audit rows are in PostgreSQL and transfer completion audit is in the same transaction as balances and ledger.
- Configure daily and per-transfer limits from approved policy; defaults equal the database numeric ceiling and should not be represented as recommended business limits.
- Protect admin tools with Cloudflare Access and MFA. WAF is defense in depth.
- Disable edge caching for all banking API endpoints; return `Cache-Control: no-store, private`.
- Browser origins are restricted by `CORS_ALLOWED_ORIGINS`; credentialed cookies are disabled, and only the API's Authorization/Content-Type/Idempotency-Key headers are allowed. CORS is not authentication; JWT and role checks remain mandatory.
- Add TLS, audit access, secrets rotation, image/dependency scanning and backup restore exercises.
- Define idempotency retention, fraud/risk policy, RPO/RTO and incident response before a production reference.
- This portfolio simulation is not a banking production system or compliance claim.

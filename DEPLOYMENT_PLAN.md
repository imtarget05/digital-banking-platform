# Deployment plan

Current implementation is local Spring Boot plus PostgreSQL. Azure/Cloudflare deployment remains unimplemented.

1. Obtain approved transfer threshold policy and configure `TRANSFER_LIMIT_PER_TRANSFER` and `TRANSFER_LIMIT_DAILY`.
2. Configure a non-production OIDC issuer, audience and `roles` claim mapping; validate JWT signature/issuer/audience with the actual identity provider.
3. Run hosted CI with PostgreSQL integration, image build, auth/transaction smoke tests and security scans.
4. Build/run the banking API image and verify health, ownership, transfer, restart and database persistence.
5. Create short-lived Azure LAB AKS only after subscription, quota and cost review.
6. Validate private ingress, workload identity, PostgreSQL and Event Hubs integration.
7. Configure GitHub OIDC and gated deployment workflow. Require plan/scan and approval before any apply.
8. Add Cloudflare Tunnel, WAF and Access only after network, TLS and no-cache behavior are tested.
9. Complete backup/restore, reconciliation, monitoring, load and recovery tests; tear down LAB and verify billable remnants.

No cloud resources, DNS changes, identity federation or `terraform apply` have occurred. Do not describe this portfolio project as production banking software.

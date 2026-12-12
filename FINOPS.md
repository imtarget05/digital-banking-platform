# FinOps — Cost estimation and budget control (Banking lead)

## Cloud reference (Azure)
- AKS (3 nodes, Standard_D2s_v5): compute is the largest driver.
- ACR Premium: image storage.
- Azure Database for PostgreSQL Flexible Server (GP_Standard_D2s_v3, 35-day backup): database.
- Azure Key Vault (Standard, RBAC): secrets.
- Azure Monitor / Log Analytics (30-day retention): observability.
- Cloudflare: DNS, WAF, Zero Trust Tunnel.

## FinOps controls
- Right-size node pool (lab: 1 node Free tier; production reference: 3 nodes).
- HPA caps max replicas (3) to bound scale-out cost.
- ACR `admin_enabled = false`, private endpoint in production reference.
- Key Vault purge protection + soft delete (7 days) to avoid accidental data loss cost.
- Budget: Azure Budget alert at 80% and 100% of monthly quota.
- Cost estimation documented per environment in `COST_ANALYSIS.md` (Banking).

## Lab cost discipline
No Azure resources are provisioned by default (`enable_cloud_resources = false`). All validation runs on kind + Docker Compose locally at near-zero cost. Cloud apply requires approved subscription, identity, and bootstrapped remote state.

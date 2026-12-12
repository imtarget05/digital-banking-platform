# Cost analysis

No subscription, region, Cloudflare plan, quota or price estimate has been verified.

| Profile | Cost approach | Cost drivers |
|---|---|---|
| LAB | Compose by default; create AKS only for a bounded exercise and delete after | AKS node compute/disks, NAT Gateway, PostgreSQL, private endpoints, logs |
| PRODUCTION_REFERENCE | Size for availability objectives and recovery requirements | Multi-zone node pools, HA database, backups, Event Hubs, NAT/egress, monitoring ingestion |

Azure Budgets are alerts, not spending caps. AKS nodes, NAT Gateway, PostgreSQL and private endpoints can incur idle charges. Current LAB Terraform config provisions one always-on `Standard_D2s_v5` node whenever enabled, so LAB is not scale-to-zero and must be used only for a bounded, approved exercise with teardown. Check retained disks/IPs after teardown. Cloudflare plan entitlements and pricing remain unverified. Obtain a region-specific estimate before provisioning.

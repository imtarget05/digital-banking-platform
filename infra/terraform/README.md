# Banking Terraform

Initial opt-in Azure/Cloudflare infrastructure source. It has not been deployed and is not production-ready. All cloud and paid data/event services default to disabled. No apply has been run.

## Profiles

- LAB resources are disabled in the checked-in example. AKS, networking and managed services can incur charges when enabled.
- `production_reference` models a private AKS cluster, VNet/subnets/NSG, private PostgreSQL, optional Event Hubs and private endpoints for Key Vault/Event Hubs. ACR uses Premium for this profile. Further private endpoints, egress policy, ingress connector, recovery settings and security review are needed before deployment.

Cloudflare configuration can create a no-cache API ruleset and Tunnel/DNS records. A cloudflared connector and Access policy application are not deployed by this Terraform yet. Never point real banking traffic at this portfolio.

## Validate offline

```sh
terraform fmt -check -recursive
terraform init -backend=false
terraform validate
```

Terraform 1.10.5 and pinned provider schemas were used for these checks. Live planning requires an Azure subscription and identity. No fake state or state file is included.

The `azurerm` backend uses Entra authentication and a dedicated, approved storage account. Use GitHub OIDC federation for CI. Configure approval-protected environments before a future deployment workflow. Keep tfvars, plan files, state and credentials out of Git.

# Terraform plan

Terraform source is now present under `infra/terraform`. No state exists and no cloud changes are authorized by this design.

Current source models Resource Group, VNet/subnets/NSG, AKS, ACR, PostgreSQL, Event Hubs, private DNS/endpoints for Key Vault/Event Hubs/ACR, Log Analytics and optional Cloudflare cache/Tunnel DNS resources. Static review found important gaps: LAB creates one always-on `Standard_D2s_v5` node; production reference has no explicit managed egress design; AKS OIDC issuer/workload identity and federated credentials are not wired; private-cluster administration path, ingress controller, cloudflared deployment and app Helm release are absent. Cloudflare Worker/Static Assets, WAF, Turnstile, Zero Trust Access and TLS policies are not implemented. Remote state has only a placeholder example. Review actual regional pricing before any future apply. No apply has occurred.

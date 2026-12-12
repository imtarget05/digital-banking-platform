# Azure architecture

Status: proposal only. Azure subscription, quota, pricing and resources have not been verified.

## LAB

Use Compose for routine work. Do not keep AKS nodes, NAT Gateway or managed PostgreSQL running for portfolio availability. Create a short-lived AKS exercise only after checking budget and quotas. Local Kubernetes can validate manifests but does not prove Azure networking. Managed PostgreSQL and Event Hubs integration are separate, time-boxed exercises.

## PRODUCTION_REFERENCE

Use a private AKS cluster with system and user node pools, private API access, controlled egress and dedicated subnets. Apply NSGs at subnet boundaries. Use private DNS and Private Link for PostgreSQL, Key Vault, ACR and event services where supported. Workloads authenticate with Entra Workload ID. Cloudflare Tunnel publishes only required ingress and Access protects admin tools. Define zone redundancy, backups, restore drills and RPO/RTO.

```mermaid
flowchart TB
  CF[Cloudflare DNS / WAF] --> Tunnel[Cloudflare Tunnel]
  Admin --> Access[Cloudflare Access] --> Tunnel
  Tunnel --> Ingress[Private AKS ingress]
  subgraph VNet
    Ingress --> App[Spring Boot]
    App --> PG[(Private Azure PostgreSQL)]
    App --> EH[Event Hubs Kafka endpoint]
    App --> KV[Key Vault]
    App --> Mon[Azure Monitor / OTEL]
  end
  GitHub -->|OIDC| Identity[Azure federated identity]
  Identity --> AKS[AKS / ACR]
```

References: [AKS private clusters](https://learn.microsoft.com/azure/aks/private-clusters), [AKS network concepts](https://learn.microsoft.com/azure/aks/concepts-network), [Workload ID](https://learn.microsoft.com/azure/aks/workload-identity-overview), [Event Hubs Kafka](https://learn.microsoft.com/azure/event-hubs/azure-event-hubs-kafka-overview), [PostgreSQL networking](https://learn.microsoft.com/azure/postgresql/flexible-server/concepts-networking).

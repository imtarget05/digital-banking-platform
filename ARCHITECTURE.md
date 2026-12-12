# Architecture

Spring MVC handles account and transfer APIs behind an OAuth2 resource server. OIDC issuer and audience validate JWTs; local HMAC verification is only for isolated development/tests. Customer ownership is keyed by validated JWT subject. One JPA transaction changes source and destination balances, inserts the transfer, two ledger entries, an audit event, and a durable outbox event. PostgreSQL row locks serialize balance updates; locked entities are refreshed after acquisition to avoid stale persistence-context state. A transaction-scoped advisory lock serializes an idempotency key even when requests target disjoint accounts. Flyway owns schema changes. This implementation currently runs locally with Docker Compose.

The AWS Emulator profile publishes outbox events to local SQS and consumes transaction notifications idempotently using a PostgreSQL processed-event key. Consumer side effects are audit-only; they never mutate balances or ledger. Outbox retries are bounded and failures reach a durable `DEAD` state. Azure Event Hubs publishing is implemented behind the same port and remains opt-in pending Azure identity/namespace validation.

Transaction history is read-only and paginated. Transfer limits are configurable and must be set from approved policy. The admin reconciliation route delegates to the read-only `LedgerReconciliationService` and persists an audit event. No AI service participates in money movement.

## Target deployment profiles

```mermaid
flowchart LR
  User --> CF[Cloudflare DNS / WAF]
  Admin --> Access[Cloudflare Zero Trust Access]
  CF --> Tunnel[Cloudflare Tunnel]
  Access --> Tunnel
  Tunnel --> Ingress[Private AKS ingress]
  Ingress --> API[Spring Boot API]
  API --> PG[(Private Azure PostgreSQL)]
  API --> Bus[Azure Event Hubs Kafka endpoint]
  API --> KV[Key Vault via Workload Identity]
  API --> Mon[Azure Monitor / OTEL]
  GitHub -->|OIDC federated identity| Azure[ACR / AKS]
```

LAB starts with Compose. AKS is created only for bounded exercises and torn down afterwards. `PRODUCTION_REFERENCE` describes private access, segmented subnets, private data services, workload identity, HA and recovery. No Azure resources are deployed today.

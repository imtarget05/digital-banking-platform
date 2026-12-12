# Multi-cloud architecture boundaries

## Deployment target (unchanged)

Azure + Cloudflare remains the official architecture. Azure AKS, Azure PostgreSQL, Event Hubs and Azure identity/network controls continue to represent the banking deployment profile. Cloudflare provides the edge and Zero Trust layer. No Azure Terraform has been removed or redirected.

## Local emulator profile (additional)

```mermaid
flowchart LR
  Java[Banking Spring Boot] --> PG[(PostgreSQL: authoritative ledger)]
  Java --> Outbox[(Transactional outbox: same transfer transaction)]
  Outbox -->|aws-emulator profile| SQS[AWS Emulator SQS]
  Outbox -->|azure profile, opt-in| EH[Azure Event Hubs]
  SQS --> Consumer[Idempotent notification consumer]
  Consumer --> Audit[(PostgreSQL processed events and audit)]
  Reconcile[Reconciliation export] -->|optional adapter profile| S3[AWS Emulator S3]
  Local[Developer / CI runner] -->|HTTPS, loopback only| Emu[AWS Emulator :9297]
  Emu --> S3
  Emu --> SQS
  Emu --> Other[Local AWS API subset]
```

The AWS profile is intended to exercise SDK endpoint wiring and a small set of AWS API interactions on a developer machine or hosted CI. It is not a production deployment alternative and has no user traffic. Java SDK v2 adapters implement object storage (S3), event publishing (SQS), and notification publishing (SNS) behind ports. The transfer writes a durable outbox event in the same PostgreSQL transaction as its ledger entries. The AWS Emulator profile publishes outbox events to SQS, and the notification consumer records event IDs and audit activity transactionally before acknowledging. Consumers do not change balances or ledger entries. Outbox retries are bounded and end in a durable `DEAD` state.

The Azure Event Hubs producer adapter is source-implemented with Azure SDK 5.22.1 and `DefaultAzureCredential`; it is opt-in with `AZURE_EVENTS_ENABLED=true`. It compiled locally but has not been exercised against Azure. There is no Azure consumer implementation or live Event Hubs evidence yet.

No AWS Cloud deployment, hosted AWS credentials, VPC, real AWS state, or security validation is part of this profile. Emulator DLQ redrive did not move the test poison message, so DLQ behavior remains blocked/unverified. This profile is not equivalent to production AWS.

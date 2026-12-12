# Banking service mapping: Azure target and AWS Emulator lab

| Need | Primary Azure deployment | Optional AWS Emulator lab | Boundary |
|---|---|---|---|
| Ledger and transaction records | Azure Database for PostgreSQL Flexible Server | Local PostgreSQL only | Never move ledger/saldo to DynamoDB or object storage. |
| Reconciliation report archive | Azure Blob Storage | S3 emulator | Synthetic export files only; parity not assumed. |
| Transaction notification queue | Azure Event Hubs / selected Azure messaging design | SQS emulator | No claim that SQS is Kafka/Event Hubs compatible. |
| Event publication | Transactional outbox to Azure Event Hubs using opt-in Event Hubs producer | Java SDK v2 `EventPublisherPort` adapter to SQS Emulator | AWS transfer-to-outbox-to-SQS is locally E2E tested. Azure adapter is source-implemented/compiled but no live Azure send has been tested. SQS is not asserted to be Kafka/Event Hubs compatible. |
| Notification consumption | Azure consumer design remains to be selected | Idempotent PostgreSQL-backed notification consumer | Consumer writes only processed-event and audit records; it never changes balances or ledger. |
| Secrets | Azure Key Vault + managed identity | Secrets Manager emulator API | Emulator values are local test fixtures, never real credentials. |
| Identity | Microsoft Entra ID / AKS Workload Identity | Emulator-issued credentials for local SDK | Not interchangeable; no IAM security acceptance. |
| Logs/metrics | Azure Monitor + OpenTelemetry | CloudWatch API subset | Not a production observability substitute. |
| Container orchestration | Azure AKS | None currently tested | EKS fidelity scores do not mean a functioning cluster. |

The AWS profile is opt-in; `local` and `azure` profiles remain independent. Azure remains the deployment target and ledger authority.

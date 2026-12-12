# AWS Emulator compatibility snapshot

Snapshot for emulator `1.0.1192`, fidelity scores generated `2026-12-11T08:34:31Z` from the official release asset `scores.json.gz` (SHA-256 `843203fc1e87bfe66e2c11e24101addb78f7c41ec4338e96b3e940722839d944`, commit `cd79dee37406af09beb452b7b006eed74a010dbf`). The percentages below are pass counts among published fidelity units for matching service namespaces, not coverage percentages, and broad service families can include many unrelated APIs. Scores are not a substitute for the lab smoke checks.

| Service/API family | Official fidelity units passed | Local exercised here | Status | Notes |
|---|---:|---|---|---|
| STS | 421/498 (84.5%) | `GetCallerIdentity` | PARTIALLY_SUPPORTED | Emulator identity is account `000000000000`; not AWS identity. |
| IAM | 1439/1683 (85.5%) | Create/delete role | PARTIALLY_SUPPORTED | IAM authorization is explicitly not suitable for security validation. |
| S3 | 3927/4420 (88.8%) | Bucket, upload/download, byte comparison, cleanup | PARTIALLY_SUPPORTED | Broad API score has mismatches; bucket policies/security not validated. |
| SQS | 1925/2122 (90.7%) | Queue API, outbox send, consumer receive/delete, visibility retry | PARTIALLY_SUPPORTED | Duplicate consumer is deduplicated in PostgreSQL. Emulator failed to move poison message to the configured DLQ; redrive remains blocked/unverified. |
| SNS | 774/827 (93.6%) | Create topic, publish, delete | PARTIALLY_SUPPORTED | Delivery/subscription semantics not tested. |
| Secrets Manager | 565/593 (95.3%) | Create/get synthetic value/delete | PARTIALLY_SUPPORTED | No real secrets; rotation and KMS behavior not tested. |
| CloudWatch API family | 2934/3280 (89.5%) | CloudWatch Logs group create/list/delete | PARTIALLY_SUPPORTED | Metrics, alarms and log ingestion not tested. |
| DynamoDB | 3325/3544 (93.8%) | None | PARTIALLY_SUPPORTED | Local lab not exercised; not a ledger store; PostgreSQL remains authoritative. |
| Lambda | 3993/4846 (82.4%) | None | PARTIALLY_SUPPORTED | Fidelity exists; runtime execution is not established by this report. |
| EventBridge | 1344/1455 (92.4%) | None | PARTIALLY_SUPPORTED | No event routing integration test. |
| Kinesis | 806/876 (92.0%) | None | PARTIALLY_SUPPORTED | Stream processing not tested. |
| EC2 | 3513/4350 (80.8%) | None | PARTIALLY_SUPPORTED | API/control-plane score only; no VM capability claim. |
| VPC APIs | 23/30 (76.7%) | None | PARTIALLY_SUPPORTED | Network behavior not established. |
| RDS | 910/1102 (82.6%) | None | PARTIALLY_SUPPORTED | Database runtime is not established; keep PostgreSQL local/Azure. |
| ECS | 957/1108 (86.4%) | None | PARTIALLY_SUPPORTED | Container runtime not established. |
| EKS | 416/484 (86.0%) | None | PARTIALLY_SUPPORTED | No Kubernetes control plane/runtime validation. |
| MSK/Kafka | 277/348 (79.6%) | None | PARTIALLY_SUPPORTED | Does not establish a Kafka broker or protocol-compatible event path. |

No requested service is marked `SUPPORTED_AND_TESTED`: the subset of APIs exercised here is real, but each broader service has untested behavior and non-zero mismatches in the published fidelity suite. No requested API family is marked `UNSUPPORTED` from the available release score file; absence of local use is recorded as `NOT_TESTED` where applicable.

Sources: [fidelity guide](https://docs.aws.amazon.com/emulator/latest/userguide/fidelity.html), [versioning](https://docs.aws.amazon.com/emulator/latest/userguide/versioning.html), and the official release asset cited above. AWS Emulator fidelity tests do not cover every behavior.

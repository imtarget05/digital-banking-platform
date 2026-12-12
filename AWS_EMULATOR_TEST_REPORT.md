# AWS Emulator integration test report

Run date: 2026-12-11 UTC. Source from `agent/aws-emulator` commits `db79e60`, `b48b607`, `0a8e641` was locally integrated into Banking `development`; subsequent outbox/Azure adapter integration is included in the current local development tree. This report is for x86_64 Linux. No AWS Cloud account, credentials, or resources were used.

## Outcomes

| Check | Status | Evidence |
|---|---|---|
| Official package source and pinned version | PASS | LTS package 1.0.1192; SHA-256 `f46f32fa62cd9897d7816a3b694c758eef74396801e3a713f5803ffa8ba8d4d6`; GPG good signature by published AWS key fingerprint. |
| AWS CLI version | PASS | `aws-cli/2.43.7`, above official minimum 2.35.0. |
| Codex Agent Toolkit skill | PASS | `aws agent-toolkit add-skill --skill-name aws-emulator --region us-east-1` returned installed v2 to Codex; `~/.agents/skills/aws-emulator/SKILL.md` and references were verified. No AWS credentials were supplied. |
| Emulator runtime and TLS health | LOCAL_EMULATOR_VALIDATED | `aws-emulator --version` reported 1.0.1192; `curl --cacert ~/.aws/emulator/9297/ca.pem https://127.0.0.1:9297/__admin/health` returned `ok`. |
| Start/stop scripts | PASS | Detached via `setsid`, bound loopback, health check succeeded, endpoint verification passed, stop sent SIGTERM and the endpoint stopped serving. |
| Telemetry disabled, auth on, loopback bind | LOCAL_EMULATOR_VALIDATED | Process launched with `--telemetry off --auth on --bind 127.0.0.1 --port 9297`; startup output reported telemetry disabled. |
| AWS endpoint identity isolation | PASS | AWS CLI STS `GetCallerIdentity` returned `Account=000000000000`, ARN `arn:aws:iam::000000000000:user/emulator`; no real keys/profile passed. |
| S3 round trip | PASS | Created local bucket, uploaded synthetic text report, downloaded it, `cmp` matched bytes, then deleted object and bucket. |
| SQS API smoke | PASS | Created queue, sent synthetic message, received exact body, deleted queue. Transfer outbox event delivery and consumer idempotency are also exercised below. |
| SNS API smoke | PASS | Created topic, published synthetic message and deleted topic. Delivery was not tested. |
| Secrets Manager API smoke | PASS | Created a dummy fixture value, read it back, force-deleted it. No real secret used. |
| CloudWatch Logs API smoke | PASS | Created/listed/deleted synthetic log group. Log ingestion, metrics and alarms not tested. |
| IAM API smoke | PASS | Created and deleted a synthetic role. IAM policy evaluation is not security-tested. |
| Terraform fmt/init/validate/plan | PASS | `fmt -check -recursive`, `init -backend=false`, `validate` passed with `hashicorp/aws` 6.75.0; final clean plan contained 6 resources. |
| Terraform apply with S3 resource | FAIL | Initial eight-resource plan hung on provider `S3 Control: ListTagsForResource` (canceled after 2m30s). CLI confirmed S3 bucket creation; its state entry was removed and only this synthetic emulator bucket was deleted via verified loopback AWS CLI. S3 Terraform resource is excluded because documented S3 Control host-prefix behavior cannot reach the emulator. AWS CLI S3 smoke remains PASS. |
| Terraform apply/idempotency/destroy without S3 | PASS | From empty emulator state, Terraform created 6 resources. A second `plan -detailed-exitcode` returned 0 and reported `No changes`; `destroy -auto-approve` destroyed all 6. AWS CLI list calls confirmed queues, topic, secret metadata, log group and IAM role were absent afterwards. |
| Fail-closed endpoint guard | PASS | Correct loopback URL and STS account accepted; substituting `https://aws.amazon.com` exited 20 before any request. |
| AWS SDK v2 compile and Spring profiles | PASS | AWS SDK `2.46.7` compiles; `local`, `azure`, `aws-emulator` property profiles exist. SDK clients load only emulator credentials and CA from `~/.aws/emulator/9297`, validate the exact loopback endpoint and `us-east-1`. |
| Java SDK and Spring adapters | LOCAL_EMULATOR_VALIDATED | AWS SDK v2 `2.46.7`; S3 byte/checksum round-trip, SQS event and SNS publish tested. Endpoint is fixed to HTTPS loopback and emulator CA; no verification bypass. |
| Transfer-to-outbox-to-SQS E2E | LOCAL_EMULATOR_VALIDATED | `completedTransferUsesTransactionalOutboxAndConsumerDeduplicates`: actual Banking controller transfer commits balances, double-entry ledger, audit and outbox on PostgreSQL; outbox publisher sends event to the emulator queue; consumer persists processed ID and audit before SQS delete. |
| Duplicate event handling | PASS | Same E2E redelivers the transfer event; `processed_events` and consumer audit side effect remain unique. Consumer performs no money/ledger update. |
| Outbox failure/retry exhaustion | PASS | `outboxRetriesAreBoundedWhenQueueIsUnavailable`: failed sends retain the durable row, increment attempts, and reach `DEAD` after five tries. Ledger and balances remain unchanged by publishing failure. |
| Consumer failure recovery | LOCAL_EMULATOR_VALIDATED | `failedNotificationProcessingDoesNotAcknowledgeTheQueueMessage`: malformed message fails processing and becomes receivable again after visibility timeout. |
| SQS DLQ redrive | BLOCKED | Configured a synthetic redrive policy and repeatedly received a poison message, but the emulator did not deliver it into the DLQ. Do not treat redrive as validated. |
| Full Banking + AWS Emulator suite | LOCAL_EMULATOR_VALIDATED | `mvn --settings /tmp/maven-settings-proxy.xml -Dmaven.repo.local=/tmp/m2-deps --batch-mode verify -Daws.emulator.integration=true` returned `BUILD SUCCESS`: 19 tests, 0 failures/errors/skips. PostgreSQL 16.16 applied Flyway V3; AWS requests used only the verified loopback emulator. |
| Azure profile regression | PASS | `mvn --settings /tmp/maven-settings-proxy.xml -Dmaven.repo.local=/tmp/m2-deps --batch-mode -Dspring.profiles.active=azure -Dtest=BankingAcceptanceTest test`: 15 PostgreSQL tests passed with Event Hubs disabled by default and no AWS emulator credentials. This is application/profile smoke evidence, not an Azure cloud test. |
| Azure Event Hubs adapter | IMPLEMENTED | Azure SDK BOM `1.3.10`, Event Hubs `5.22.1`, Azure Identity `DefaultAzureCredential`; compile passed. No namespace or Entra identity was supplied, so live send is NOT_TESTED. |
| AWS-hosted CI | NOT_TESTED | Workflow is configured for emulator install, API smoke, Java integration tests, Terraform apply/convergence/destroy, cleanup and artifacts. No GitHub Actions run has been executed. |
| AWS Cloud | NOT_TESTED | No AWS account or credentials used; no `AWS_CLOUD_VALIDATED` state is claimed. |

## Host/resource context

Linux x86_64, 3 vCPU, 9.7 GiB RAM (8.9 GiB available at baseline measurement), `/workspace` disk 7.9 GiB total with about 1.0 GiB free at measurement. The `.deb` compressed package was 289,334,248 bytes; the emulator executable is 1,358,761,872 bytes and was extracted into `/dev/shm` (tmpfs, not workspace disk). The AWS CLI install is also under `/dev/shm`. Peak emulator RSS was not separately measured. Docker is available with two shared PostgreSQL containers; no Docker image or volume was removed.

Shell scripts passed `bash -n`. PyYAML parsed the workflow syntax; its YAML 1.1 parser treats GitHub's `on` key as boolean `true`, so this was only a syntax parse, not an Actions schema check. `actionlint` was unavailable.

`detect-secrets` 1.5.0 reported six heuristic matches in tracked source: synthetic PostgreSQL passwords for ephemeral test services, the CI-only HS256 test secret, and the published AWS key fingerprint. These were reviewed as non-production fixtures/metadata; no AWS access key, private key, emulator credential file, CA private key, or Terraform state is committed. The default application datasource password was changed to require `DATABASE_PASSWORD` injection.

## Remaining evidence

Remaining: run hosted workflow and capture its URL, commit SHA and job results; verify SQS DLQ redrive in a supported environment; test Azure Event Hubs against an approved Azure namespace/identity; add an Azure consumer if required. This evidence is local emulator validation, not production AWS/Azure acceptance.

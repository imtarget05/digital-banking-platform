# Reliability — Health check, Rollback, Backup/Restore (Banking)

## Health checks
The Deployment exposes `/api/health` which verifies database readiness (`SELECT 1`).
- `startupProbe`: allows slow cold start (up to 150 s).
- `readinessProbe`: gates traffic; failing pods removed from Service endpoints.
- `livenessProbe`: restarts unhealthy containers.
Probes: period 10 s, timeout 5 s, failureThreshold 3 → unhealthy detected within ~30 s.

## Rollback
Helm manages immutable image tags. `helm rollback <release> <revision>` restores the prior image tag and replica count. PostgreSQL data persists on the volume, so rollback does not lose committed transactions.

## Backup / restore (reference)
- PostgreSQL: `pg_dump` scheduled CronJob → object storage (Azure Blob / S3); point-in-time recovery via WAL archiving (production reference).
- Local: volume snapshot or `pg_dump` to a backup container before destructive operations.
- Restore test: restore dump to a fresh instance and run `LedgerReconciliationService` to confirm balance invariant.

## Recovery objective (lab)
- RTO: < 5 min (rollback + probe recovery).
- RPO: 0 for committed transactions (single-node PostgreSQL in lab; synchronous replication + backups in production reference).

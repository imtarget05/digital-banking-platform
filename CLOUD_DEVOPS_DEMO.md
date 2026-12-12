# Cloud & DevOps — Failure Recovery Demo (Banking lead)

## Objective
Demonstrate that a failed application version is detected via health check + monitoring, rolled back, and the service recovers — proving operational reliability, not just CRUD.

## Stack
- kind local Kubernetes cluster (see `kind-config.yaml`)
- Helm chart `helm/digital-banking`
- Deployment with liveness/readiness/startup probes + PDB + HPA-ready
- Observability: OpenTelemetry Collector + Prometheus + Grafana

## Demo steps (evidence to capture)

### 1. Deploy healthy version
```sh
kind create cluster --config kind-config.yaml
helm install digital-banking ./helm/digital-banking \
  --set replicaCount=1 \
  --set image.tag=v1.0.0
kubectl rollout status deployment/digital-banking
kubectl get pods -l app.kubernetes.io/name=digital-banking
```
Expected: all probes pass, `Ready: 1/1`, `AVAILABLE` condition True.

### 2. Inject failing version
Build an image `v1.0.1-broken` whose `/api/health` returns HTTP 500 (or crashes on startup).
```sh
helm upgrade digital-banking ./helm/digital-banking \
  --set image.tag=v1.0.1-broken
```
Expected: liveness probe fails → Kubernetes restarts container; readiness fails → Service removes pod from endpoints.

### 3. Detect via monitoring
Prometheus scrape shows `up == 0` for `digital-banking`; Grafana alert (or dashboard panel) fires on `kube_pod_container_status_restarts_total` increase and `probe_failure`.
Expected: MTTR detection window < 60 s (probe period 10 s × failureThreshold 3).

### 4. Rollback
```sh
helm rollback digital-banking 1
# or
helm upgrade digital-banking ./helm/digital-banking --set image.tag=v1.0.0
kubectl rollout status deployment/digital-banking
```
Expected: new revision runs v1.0.0, probes pass, service endpoints restored.

### 5. Verify recovery
```sh
curl http://localhost:8080/api/health   # via port-forward or ingress
# returns {"status":"ok","database":"ok"}
```
Expected: service recovered; transaction data preserved (PostgreSQL volume persists across rollback).

## Evidence artifacts
- `reports/failure-recovery/` — screenshots/logs of: healthy state, failing version, Prometheus alert, rollback command, recovered health check.
- `kubectl rollout history deployment/digital-banking` — revision history showing v1.0.0 → v1.0.1-broken → v1.0.0.
- `kubectl describe pod` — restart reason and probe failure messages.

## Reliability controls (code + config)
- `livenessProbe` / `readinessProbe` / `startupProbe` on `/api/health` (deployment.yaml)
- `PodDisruptionBudget` minAvailable: 1 (pdb.yaml)
- `HorizontalPodAutoscaler` CPU-based (hpa.yaml)
- `NetworkPolicy` least-privilege egress (networkpolicy.yaml)
- Secrets via `Secret` referenced by `secretKeyRef` — no plaintext credentials in image/env
- Rollback via Helm revision history (immutable image tags)

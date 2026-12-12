# Architecture decision record

## Accepted: Azure + Cloudflare target

Date: 2026-12-11. Keep Java/Spring Boot and PostgreSQL. Use AKS for a bounded enterprise infrastructure lab and as a production reference. Use Cloudflare for edge security, Tunnel and Zero Trust Access. Azure owns workload, network and data services. This is a proposal only.

## Consequences

AKS enables networking and orchestration learning but has persistent cost drivers. Local Compose remains the normal development mode. Do not cache banking API data at edge. Event Hubs Kafka endpoint is a candidate once the transactional outbox exists and integration tests run. AWS in prior portfolio notes is historical, not active target. Do not claim production banking compliance.

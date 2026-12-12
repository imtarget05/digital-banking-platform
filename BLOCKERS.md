# Sprint 2 blockers

- **BLOCKED: business policy source missing.** `/workspace/research/business-domain-analysis.md` was referenced for this task but is absent. No transfer limit threshold or retention policy is inferred. Limits are configuration-driven; defaults equal the storage ceiling and must be replaced with approved values before a business deployment. Current implementation applies the daily cap per source account on a UTC day; confirm that scope/reset policy before deployment.
- **BLOCKED: production identity configuration.** OIDC issuer, audience, roles claim mapping and signing algorithm must be confirmed for the chosen Entra tenant/application before cloud deployment. Tests use locally signed synthetic JWTs only.
- **NOT TESTED: denial audit.** Persistent audit currently records successful authenticated business actions. Rejected/unauthenticated requests and authorization denials are not persisted.

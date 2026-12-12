# AWS Emulator security and fidelity limitations

- The official AWS guide says not to use AWS Emulator to test application security. IAM policies, resource policies, KMS policies, cross-account/region authorization and other security controls do not behave as AWS does.
- Emulator-issued credentials are ephemeral and valid only for that run. The endpoint's account is synthetic (`000000000000`).
- The emulator is local software running with the current OS user's permissions. Keep it bound to loopback; do not expose its API or resource ports to another user or the internet.
- Keep SigV4 authentication on. Do not use `--auth off` for this lab.
- Only synthetic data belongs in this emulator. Never use real customer, transaction or secret data.
- Telemetry is disabled in scripts. The emulator keeps resources in memory and discards them on clean shutdown; this is not durable storage or a backup mechanism.
- API fidelity is incomplete and release-specific. The published fidelity suite has mismatches; passing local API calls cannot establish full service behavior.
- A successful EC2, ECS, EKS, RDS or Lambda API/control-plane call does not prove real compute, database, container or function runtime capabilities.
- Do not infer AWS Cloud validity, compliance, availability, scale, regional behavior, networking isolation, IAM correctness, or operational readiness from local tests.
- Review the official [security guide](https://docs.aws.amazon.com/emulator/latest/userguide/security.html) and [fidelity guide](https://docs.aws.amazon.com/emulator/latest/userguide/fidelity.html) before changing this profile.

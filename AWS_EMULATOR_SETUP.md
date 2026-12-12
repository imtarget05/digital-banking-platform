# AWS Emulator local profile

This is an optional local testing profile for Digital Banking. Azure + Cloudflare remain the deployment target. AWS Emulator is not AWS Cloud and does not validate production fidelity, security, scaling, or resilience.

## Verified release in this workspace

- AWS Emulator `1.0.1192`, x86_64 Debian package from the official AWS LTS package feed.
- Package URL: `https://downloads.aws.com/aws-emulator/packages/aws-emulator/LTS/aws-emulator_1.0.1192-1_amd64.deb`
- Package SHA-256: `f46f32fa62cd9897d7816a3b694c758eef74396801e3a713f5803ffa8ba8d4d6`.
- AWS GPG signature verified with fingerprint `98BC F336 A3BE 53B7 34E9 67C5 2E5B F49B D940 F624` from the official AWS key URL. GPG reported a good signature; the key was not independently certified by a trust chain in this ephemeral workspace.
- Extracted to `/dev/shm/aws-emulator-install` instead of installing system-wide. The binary occupies about 1.3 GiB; it resides in RAM-backed tmpfs and disappears when the workspace resets.
- Telemetry is explicitly disabled. Authentication remains on. The process is bound to `127.0.0.1:9297`.
- AWS CLI `2.43.7` is installed only under `/dev/shm/awscli-bin` in this workspace. Required CLI floor in the official guide is `2.35.0`.
- No real AWS credentials were used. The emulator-generated credentials were read from `~/.aws/emulator/9297/` and were not copied into the repository.

## Start and verify

Use a verified official package installation and set `AWS_EMULATOR_BIN` where it is not on `PATH`:

```bash
export AWS_EMULATOR_BIN=/opt/aws-emulator/bin/aws-emulator
scripts/start-aws-emulator.sh
export AWS_ENDPOINT_URL=https://127.0.0.1:9297
export AWS_REGION=us-east-1 AWS_DEFAULT_REGION=us-east-1
export AWS_SHARED_CREDENTIALS_FILE="$HOME/.aws/emulator/9297/emulator_credentials"
export AWS_CONFIG_FILE="$HOME/.aws/emulator/9297/config"
export AWS_CA_BUNDLE="$HOME/.aws/emulator/9297/ca.pem"
export AWS_EC2_METADATA_DISABLED=true AWS_DISABLE_HOST_PREFIX_INJECTION=true
scripts/verify-aws-endpoint.sh
```

The verification script requires the exact loopback HTTPS URL, generated credential/config/certificate files, mode `0600` on emulator credentials, a healthy TLS endpoint, and STS account `000000000000`. It removes credential environment variables when calling AWS CLI. Never add `--no-verify-ssl`, use `--auth off`, or substitute a real profile.

Terraform operations must go through `scripts/terraform-aws-emulator.sh`, which first performs this check and pins provider endpoints to the loopback URL. To run the Java SDK v2 integration profile, use `scripts/test-banking-aws-emulator.sh` while PostgreSQL is available. Start Terraform with the commands in [AWS_TERRAFORM_LAB.md](AWS_TERRAFORM_LAB.md).

## Skill installation

Installed with AWS CLI 2.43.7 using `aws agent-toolkit add-skill --skill-name aws-emulator --region us-east-1`. The CLI reported `Installed aws-emulator (v2) to Codex — ~/.agents/skills/`. Verified `~/.agents/skills/aws-emulator/SKILL.md` and its `references/` files exist. No AWS credentials were supplied to this skill-download command. The skill is user-level Codex state, outside this repository.

## Official references

- [AWS Emulator Linux install](https://docs.aws.amazon.com/emulator/latest/userguide/getting-started-linux.html)
- [Pointing the AWS SDK at the emulator](https://docs.aws.amazon.com/emulator/latest/userguide/point-sdk-to-emulator.html)
- [AWS Emulator security guidance](https://docs.aws.amazon.com/emulator/latest/userguide/security.html)
- [Versioning and pinning](https://docs.aws.amazon.com/emulator/latest/userguide/versioning.html)
- [AWS Emulator releases](https://github.com/aws/aws-emulator/releases)

# AWS Emulator Terraform lab

Terraform state is local to `infra/aws-emulator/` and ignored by Git. It is isolated from the Azure backend and state. The pinned AWS provider is `hashicorp/aws` `6.75.0`; all declared service endpoints are explicitly set to `https://127.0.0.1:9297` and validated to that exact value.

The lab provisions SQS notification and DLQ queues, an SNS topic, a metadata-only Secrets Manager resource, a short-retention CloudWatch Logs group, and an IAM role to exercise resource APIs. It does not store credentials, real customer data, account balances or ledger state. IAM resources are API experiments only. S3 bucket/object smoke tests work through AWS CLI, but Terraform `aws_s3_bucket` currently hangs in the AWS provider's `S3Control ListTagsForResource` refresh; AWS documentation states S3 Control prepends the account ID to the host and cannot be routed to this emulator endpoint. S3 is excluded from this Terraform apply until endpoint/provider behavior changes.

## Commands

```bash
scripts/start-aws-emulator.sh
export AWS_ENDPOINT_URL=https://127.0.0.1:9297
export AWS_REGION=us-east-1 AWS_DEFAULT_REGION=us-east-1
export AWS_SHARED_CREDENTIALS_FILE="$HOME/.aws/emulator/9297/emulator_credentials"
export AWS_CONFIG_FILE="$HOME/.aws/emulator/9297/config"
export AWS_CA_BUNDLE="$HOME/.aws/emulator/9297/ca.pem"
export AWS_EC2_METADATA_DISABLED=true AWS_DISABLE_HOST_PREFIX_INJECTION=true
scripts/terraform-aws-emulator.sh fmt -check -recursive
scripts/terraform-aws-emulator.sh init -backend=false
scripts/terraform-aws-emulator.sh validate
scripts/terraform-aws-emulator.sh plan -out=lab.tfplan
scripts/terraform-aws-emulator.sh apply lab.tfplan
scripts/terraform-aws-emulator.sh plan -detailed-exitcode
scripts/terraform-aws-emulator.sh destroy -auto-approve
```

The wrapper runs endpoint, TLS, credential-file and STS checks before each command. `AWS_ENDPOINT_URL` must be exact loopback; the provider's per-service overrides are explicit too. Review the plan output. Do not run ordinary `terraform` commands from this directory; do not add cloud credentials or Azure remote-state config. The plan file and state are local artifacts and must not be committed.

AWS Emulator holds resources in memory, so a clean stop also removes them. The lab's `destroy` is still required to prove provider cleanup before stopping. Do not use this profile to evaluate permissions, security policies, production behavior, capacity or availability.

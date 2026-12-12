#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
emu_dir="$HOME/.aws/emulator/9297"
export AWS_ENDPOINT_URL=https://127.0.0.1:9297 AWS_REGION=us-east-1 AWS_DEFAULT_REGION=us-east-1
export AWS_SHARED_CREDENTIALS_FILE="$emu_dir/emulator_credentials" AWS_CONFIG_FILE="$emu_dir/config" AWS_CA_BUNDLE="$emu_dir/ca.pem"
export AWS_EC2_METADATA_DISABLED=true AWS_DISABLE_HOST_PREFIX_INJECTION=true AWS_PAGER=''
unset AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY AWS_SESSION_TOKEN AWS_PROFILE AWS_DEFAULT_PROFILE AWS_WEB_IDENTITY_TOKEN_FILE AWS_ROLE_ARN AWS_ROLE_SESSION_NAME AWS_CONTAINER_CREDENTIALS_RELATIVE_URI AWS_CONTAINER_CREDENTIALS_FULL_URI AWS_CONTAINER_AUTHORIZATION_TOKEN AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE || true
export AWS_CLI_BIN="${AWS_CLI_BIN:-$(command -v aws || true)}"
"$root/scripts/verify-aws-endpoint.sh"
cd "$root"
maven_args=(--batch-mode)
if [[ -n "${MAVEN_SETTINGS:-}" ]]; then maven_args+=(--settings "$MAVEN_SETTINGS"); fi
if [[ -n "${MAVEN_REPO_LOCAL:-}" ]]; then maven_args+=("-Dmaven.repo.local=$MAVEN_REPO_LOCAL"); fi
exec "${MAVEN_BIN:-./mvnw}" "${maven_args[@]}" -Daws.emulator.integration=true -Dtest=AwsEmulatorAdapterIntegrationTest test

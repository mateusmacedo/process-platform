#!/usr/bin/env bash
# NOTE: carregado com `source`. O segredo do app client não passa por aqui: o
# próprio BFF o lê do Secrets Manager do Floci na partida.

export AWS_ENDPOINT_URL="${AWS_ENDPOINT_URL:-http://localhost:4566}"
export AWS_REGION="${AWS_REGION:-us-east-1}"
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER=""

contract_value() {
  local path="$1"
  aws ssm get-parameter --name "/playground/local/${AWS_REGION}/${path}" --query Parameter.Value --output text
}

oauth_base_url="$(contract_value platform/cognito-user-pool/oauth-base-url)"

export PORT="${PORT:-4020}"
export PUBLIC_BASE_URL="$(contract_value backoffice/panel/base-url)"
export OIDC_ISSUER="$(contract_value platform/cognito-user-pool/issuer)"
export OIDC_CLIENT_ID="$(contract_value backoffice/cognito-client/id)"
export OIDC_CLIENT_SECRET_ARN="$(contract_value backoffice/cognito-client/secret-arn)"
export OIDC_LOGOUT_URL="${oauth_base_url}/logout"
export OIDC_REVOCATION_URL="${oauth_base_url}/oauth2/revoke"
export ACCESS_BASE_URL="$(contract_value access/api/base-url)"
export BOARD_BASE_URL="$(contract_value board/api/base-url)"
export PROCESS_BASE_URL="$(contract_value process/api/base-url)"
export RUN_BASE_URL="$(contract_value run/api/base-url)"
export TASK_BASE_URL="$(contract_value task/api/base-url)"
export INTEGRATION_BASE_URL="$(contract_value integration/api/base-url)"

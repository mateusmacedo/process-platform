#!/usr/bin/env bash
# Faz o login de uma pessoa no Cognito do Floci com usuário e senha, como o BFF
# faz (ADR 0021), e imprime os tokens em JSON (access_token, id_token e
# refresh_token). Sai com erro se o provedor recusar ou pedir a troca da senha
# temporária.
#
# Uso: cognito-password-login.sh <e-mail> <senha>
set -euo pipefail

readonly email="$1"
readonly password="$2"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly prefix="/process-platform/local/${region}"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local name="$1"
  aws_local ssm get-parameter --name "${prefix}/${name}" --query Parameter.Value --output text
}

pool_id="$(ssm_value platform/cognito-user-pool/id)"
client_id="$(ssm_value backoffice/cognito-client/id)"
secret_arn="$(ssm_value backoffice/cognito-client/secret-arn)"
client_secret="$(aws_local secretsmanager get-secret-value --secret-id "${secret_arn}" \
  --query SecretString --output text | jq -r .client_secret)"
secret_hash="$(printf '%s' "${email}${client_id}" |
  openssl dgst -sha256 -hmac "${client_secret}" -binary | base64)"
readonly pool_id client_id secret_arn client_secret secret_hash

# WHY: em JSON, e não na forma abreviada da CLI, que quebra a senha com vírgula.
auth_parameters="$(jq -nc --arg username "${email}" --arg password "${password}" --arg hash "${secret_hash}" \
  '{USERNAME: $username, PASSWORD: $password, SECRET_HASH: $hash}')"
readonly auth_parameters

aws_local cognito-idp admin-initiate-auth --user-pool-id "${pool_id}" --client-id "${client_id}" \
  --auth-flow ADMIN_USER_PASSWORD_AUTH --auth-parameters "${auth_parameters}" |
  jq -e '.AuthenticationResult // empty
    | {access_token: .AccessToken, id_token: .IdToken, refresh_token: .RefreshToken}'

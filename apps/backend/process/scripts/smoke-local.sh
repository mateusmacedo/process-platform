#!/usr/bin/env bash
# Smoke test do process já implantado no Floci (`pnpm nx deploy process`): o health
# sem token e a rota mínima do /v1 sem token, com token adulterado e com o
# access token de verdade de uma pessoa descartável, apagada na saída.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=process
readonly list_path=/v1/workspaces/smoke-workspace/processes
email="${service}-smoke.$(date +%s).$$@example.com"
readonly email
readonly password='Smoke-Senha-12345'

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  aws_local ssm get-parameter --name "/playground/local/${region}/$1" --query Parameter.Value --output text
}

failed=0
ok() { printf 'ok     %s\n' "$1"; }
fail() {
  printf 'FALHA  %s\n' "$1"
  failed=1
}

expect() {
  local label="$1" actual="$2" expected="$3"
  if [[ "${actual}" == "${expected}" ]]; then
    ok "${label}"
  else
    fail "${label}: esperado ${expected}, veio ${actual}"
  fi
}

# Devolve o corpo da resposta e, na última linha, o status HTTP.
request() {
  local path="$1"
  shift
  curl -sS -w '\n%{http_code}' --max-time 60 "$@" "${api_url}${path}"
}

status_of() { tail -n 1 <<<"$1"; }
body_of() { sed '$d' <<<"$1"; }

api_url="$(ssm_value "${service}/api/base-url" 2>/dev/null)" ||
  { fail "o ${service} não está implantado no Floci (pnpm nx deploy ${service})"; exit 1; }
readonly api_url
pool_id="$(ssm_value platform/cognito-user-pool/id)"
readonly pool_id

trap 'aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true' EXIT

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke ${service}" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-code-login.sh" "${email}" "${password}" | jq -r .access_token)"
readonly access_token

expect "o health responde 200 sem token" "$(status_of "$(request /health)")" 200
expect "sem token, a lista responde 401" "$(status_of "$(request "${list_path}")")" 401
expect "com token adulterado, a lista responde 401" \
  "$(status_of "$(request "${list_path}" -H "Authorization: Bearer ${access_token}x")")" 401

response="$(request "${list_path}" -H "Authorization: Bearer ${access_token}")"
expect "com o access token, a lista responde 200" "$(status_of "${response}")" 200
expect "a lista vem vazia" "$(body_of "${response}" | jq -c .items)" "[]"

exit "${failed}"

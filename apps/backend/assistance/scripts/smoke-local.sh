#!/usr/bin/env bash
# Smoke do assistance no Floci: workspace descartável, recusas sem token, a
# configuração ligada com If-Match e um pedido de desenho que passa pela fila e
# é respondido pelo consumidor com o fornecedor determinístico. Ao fim, apaga o
# que gravou (tabelas e Cognito).
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=assistance
run_id="$(date +%s).$$"
readonly run_id
readonly email="${service}-smoke.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
readonly json_content_type='Content-Type: application/json'

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local name="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${region}/${name}" --query Parameter.Value --output text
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
  local url="$1"
  shift
  curl -sS -w '\n%{http_code}' --max-time 60 "$@" "${url}"
}

status_of() {
  local response="$1"
  tail -n 1 <<<"${response}"
}
body_of() {
  local response="$1"
  sed '$d' <<<"${response}"
}

api_url="$(ssm_value "${service}/api/base-url" 2>/dev/null)" ||
  { fail "o ${service} não está implantado no Floci (pnpm nx deploy ${service})"; exit 1; }
readonly api_url
access_url="$(ssm_value access/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
access_table="$(ssm_value access/table/name)"
assistance_table="$(ssm_value "${service}/table/name")"
readonly access_url pool_id access_table assistance_table
person_id=""
workspace_id=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
      --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" |
      delete_items "${access_table}" || true
    aws_local dynamodb scan --table-name "${assistance_table}" --filter-expression 'contains(pk, :ws)' \
      --expression-attribute-values "{\":ws\":{\"S\":\"${workspace_id}\"}}" |
      delete_items "${assistance_table}" || true
  fi
  if [[ -n "${person_id}" && "${person_id}" != null ]]; then
    aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
      --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
      delete_items "${access_table}" || true
    aws_local dynamodb delete-item --table-name "${access_table}" \
      --key "{\"pk\":{\"S\":\"PERSON#${person_id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null || true
  fi
}
trap cleanup EXIT

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke ${service}" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" | jq -r .access_token)"
readonly access_token
readonly bearer="Authorization: Bearer ${access_token}"

response="$(request "${access_url}/me" -H "${bearer}")"
person_id="$(body_of "${response}" | jq -r .id)"
response="$(request "${access_url}/workspaces" -X POST -H "${bearer}" -H "${json_content_type}" \
  -H "Idempotency-Key: smoke-${email}-workspace" --data "{\"name\":\"Smoke ${service}\"}")"
expect "o access cria o workspace do teste" "$(status_of "${response}")" 201
workspace_id="$(body_of "${response}" | jq -r .id)"
admin_role="$(body_of "$(request "${access_url}/workspaces/${workspace_id}" -H "${bearer}")" |
  jq -r '.roles[] | select(.name == "Administrador") | .id')"
response="$(request "${access_url}/workspaces/${workspace_id}/members/${person_id}" -X PUT -H "${bearer}" \
  -H "Idempotency-Key: smoke-${email}-member" -H "${json_content_type}" --data "{\"roles\":[\"${admin_role}\"]}" -H 'If-Match: "0"')"
expect "o access põe a pessoa no workspace como Administrador" "$(status_of "${response}")" 200

readonly assistance_url="${api_url}/v1/workspaces/${workspace_id}/assistance"

expect "o health responde 200 sem token" "$(status_of "$(request "${api_url}/health")")" 200
expect "sem token, a configuração responde 401" "$(status_of "$(request "${assistance_url}/settings")")" 401

etag="$(curl -sS -D - -o /dev/null --max-time 60 -H "${bearer}" "${assistance_url}/settings" |
  tr -d '\r' | awk 'tolower($1) == "etag:" {print $2}')"
response="$(request "${assistance_url}/settings" -X PUT -H "${bearer}" -H "${json_content_type}" \
  -H "If-Match: ${etag}" -H "Idempotency-Key: smoke-${run_id}-settings" \
  --data '{"enabled":true,"provider":"openai"}')"
expect "a configuração é ligada" "$(status_of "${response}")" 200

response="$(request "${assistance_url}/suggestions" -X POST -H "${bearer}" -H "${json_content_type}" \
  -H "Idempotency-Key: smoke-${run_id}-suggestion" \
  --data '{"intent":"describeProcess","text":"Um pedido é aprovado por um gestor.","base":{"draftRevision":0,"editorChange":0,"levelPath":[]}}')"
expect "o pedido de sugestão responde 202" "$(status_of "${response}")" 202
suggestion_id="$(body_of "${response}" | jq -r .id)"

suggestion_status=pending
for _ in $(seq 1 45); do
  response="$(request "${assistance_url}/suggestions/${suggestion_id}" -H "${bearer}")"
  suggestion_status="$(body_of "${response}" | jq -r .status)"
  [[ "${suggestion_status}" != pending ]] && break
  sleep 2
done
expect "o consumidor responde a sugestão pela fila" "${suggestion_status}" ready

response="$(request "${assistance_url}/suggestions/smoke-inexistente" -H "${bearer}")"
expect "uma sugestão que não existe responde 404" "$(status_of "${response}")" 404
expect "a recusa diz not_found" "$(body_of "${response}" | jq -r .error.code)" not_found

exit "${failed}"

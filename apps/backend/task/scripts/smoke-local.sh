#!/usr/bin/env bash
# Smoke test do task já implantado no Floci (`pnpm nx deploy task`): o
# health sem token; a lista do workspace e a caixa da pessoa (`/me/tasks`) sem
# token, com token adulterado e de quem não é membro; a lista e a caixa vazias
# de um workspace novo; e assumir e reatribuir uma tarefa que não existe, com o
# access token de uma pessoa descartável. Na saída, apaga a pessoa e o
# workspace.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=task
readonly resource=tasks
email="${service}-smoke.$(date +%s).$$@example.com"
readonly email
readonly password='Smoke-Senha-12345'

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
readonly access_url pool_id access_table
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
readonly foreign_list="${api_url}/v1/workspaces/smoke-workspace/${resource}"
readonly foreign_box="${api_url}/v1/workspaces/smoke-workspace/me/${resource}"

expect "o health responde 200 sem token" "$(status_of "$(request "${api_url}/health")")" 200
expect "sem token, a lista responde 401" "$(status_of "$(request "${foreign_list}")")" 401
expect "com token adulterado, a lista responde 401" \
  "$(status_of "$(request "${foreign_list}" -H "${bearer}x")")" 401

response="$(request "${foreign_list}" -H "${bearer}")"
expect "sem ser membro do workspace, a lista responde 403" "$(status_of "${response}")" 403
expect "a recusa diz forbidden" "$(body_of "${response}" | jq -r .error.code)" forbidden

expect "sem token, a caixa da pessoa responde 401" "$(status_of "$(request "${foreign_box}")")" 401
response="$(request "${foreign_box}" -H "${bearer}")"
expect "sem ser membro do workspace, a caixa responde 403" "$(status_of "${response}")" 403
expect "a recusa da caixa diz forbidden" "$(body_of "${response}" | jq -r .error.code)" forbidden

response="$(request "${access_url}/me" -H "${bearer}")"
person_id="$(body_of "${response}" | jq -r .id)"
response="$(request "${access_url}/workspaces" -X POST -H "${bearer}" -H 'Content-Type: application/json' \
  -H "Idempotency-Key: smoke-${email}-workspace" \
  --data "{\"name\":\"Smoke ${service}\"}")"
expect "o access cria o workspace do teste" "$(status_of "${response}")" 201
workspace_id="$(body_of "${response}" | jq -r .id)"
admin_role="$(body_of "$(request "${access_url}/workspaces/${workspace_id}" -H "${bearer}")" |
  jq -r '.roles[] | select(.name == "Administrador") | .id')"
response="$(request "${access_url}/workspaces/${workspace_id}/members/${person_id}" -X PUT -H "${bearer}" \
  -H "Idempotency-Key: smoke-${email}-member" \
  -H 'Content-Type: application/json' --data "{\"roles\":[\"${admin_role}\"]}" -H 'If-Match: "0"')"
expect "o access põe a pessoa no workspace como Administrador" "$(status_of "${response}")" 200

response="$(request "${api_url}/v1/workspaces/${workspace_id}/${resource}" -H "${bearer}")"
expect "no workspace dela, a lista responde 200" "$(status_of "${response}")" 200
expect "a lista do workspace novo vem vazia" "$(body_of "${response}" | jq -c .items)" "[]"

response="$(request "${api_url}/v1/workspaces/${workspace_id}/me/${resource}" -H "${bearer}")"
expect "no workspace dela, a caixa responde 200" "$(status_of "${response}")" 200
expect "a caixa do workspace novo vem vazia" "$(body_of "${response}" | jq -c .items)" "[]"

readonly missing_task="${api_url}/v1/workspaces/${workspace_id}/${resource}/smoke-inexistente"
smoke_key="smoke-$(date +%s).$$"
readonly smoke_key
response="$(request "${missing_task}/claims" -X POST -H "${bearer}" -H "Idempotency-Key: ${smoke_key}-claim")"
expect "assumir uma tarefa que não existe responde 404" "$(status_of "${response}")" 404
expect "a recusa de assumir diz not_found" "$(body_of "${response}" | jq -r .error.code)" not_found
response="$(request "${missing_task}/assignments" -X POST -H "${bearer}" -H "Idempotency-Key: ${smoke_key}-assign" \
  -H 'Content-Type: application/json' --data '{"candidates":[{"kind":"anyone"}]}' -H 'If-Match: "1"')"
expect "reatribuir uma tarefa que não existe responde 404" "$(status_of "${response}")" 404
expect "a recusa de reatribuir diz not_found" "$(body_of "${response}" | jq -r .error.code)" not_found
response="$(request "${missing_task}/priority" -X PUT -H "${bearer}" -H "Idempotency-Key: ${smoke_key}-priority" \
  -H 'Content-Type: application/json' --data '{"priority":1}' -H 'If-Match: "1"')"
expect "priorizar uma tarefa que não existe responde 404" "$(status_of "${response}")" 404
expect "a recusa de priorizar diz not_found" "$(body_of "${response}" | jq -r .error.code)" not_found

exit "${failed}"

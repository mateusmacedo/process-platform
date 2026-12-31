#!/usr/bin/env bash
# Smoke test do run já implantado no Floci (`pnpm nx deploy run`): o
# health sem token; a lista do workspace sem token, com token adulterado e de
# quem não é membro; e a lista vazia de um workspace novo, com o access token
# de uma pessoa descartável. Confere também as rotas do controle da execução
# (incidentes abertos do workspace, filhas, sinal e resolução de incidente): a
# recusa sem token e de quem não é membro, a lista vazia e a recusa da execução
# que não existe. O que precisa de uma execução viva (sinal repetido, ativação
# que não espera, pausa, filha) é do `smoke-journey.sh`. Na saída, apaga a
# pessoa e o workspace.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=run
readonly resource=runs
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
readonly signal_json='{"activationId":"activation-1","eventName":"pagamento-confirmado"}'
readonly resolution_json='{"kind":"skip"}'

post_json() {
  local url="$1" key="$2" json="$3"
  shift 3
  request "${url}" -X POST -H 'Content-Type: application/json' -H "Idempotency-Key: smoke-${key}" --data "${json}" "$@"
}

# Cada rota do controle da execução de um workspace responde o mesmo status; os
# argumentos que sobram (o cabeçalho de autorização) vão em todos os pedidos.
expect_control_routes() {
  local workspace="$1" expected="$2" label="$3"
  shift 3
  local base="${api_url}/v1/workspaces/${workspace}"
  local run_path="${base}/runs/smoke-run"
  expect "${label}, os incidentes abertos respondem ${expected}" \
    "$(status_of "$(request "${base}/incidents?state=open" "$@")")" "${expected}"
  expect "${label}, as filhas respondem ${expected}" \
    "$(status_of "$(request "${run_path}/children" "$@")")" "${expected}"
  expect "${label}, o sinal responde ${expected}" \
    "$(status_of "$(post_json "${run_path}/signals" signal "${signal_json}" "$@")")" "${expected}"
  expect "${label}, a resolução de incidente responde ${expected}" \
    "$(status_of "$(post_json "${run_path}/incidents/incident-1/resolutions" resolution "${resolution_json}" "$@")")" \
    "${expected}"
}

expect "o health responde 200 sem token" "$(status_of "$(request "${api_url}/health")")" 200
expect "sem token, a lista responde 401" "$(status_of "$(request "${foreign_list}")")" 401
expect "com token adulterado, a lista responde 401" \
  "$(status_of "$(request "${foreign_list}" -H "${bearer}x")")" 401

response="$(request "${foreign_list}" -H "${bearer}")"
expect "sem ser membro do workspace, a lista responde 403" "$(status_of "${response}")" 403
expect "a recusa diz forbidden" "$(body_of "${response}" | jq -r .error.code)" forbidden
expect_control_routes smoke-workspace 401 "sem token"
expect_control_routes smoke-workspace 403 "sem ser membro do workspace" -H "${bearer}"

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

workspace_base="${api_url}/v1/workspaces/${workspace_id}"
response="$(request "${workspace_base}/incidents?state=open" -H "${bearer}")"
expect "no workspace dela, os incidentes abertos respondem 200" "$(status_of "${response}")" 200
expect "os incidentes abertos do workspace novo vêm vazios" "$(body_of "${response}" | jq -c .items)" "[]"
expect "estado de incidente desconhecido responde 400" \
  "$(status_of "$(request "${workspace_base}/incidents?state=closed" -H "${bearer}")")" 400
expect "as filhas de uma execução que não existe respondem 404" \
  "$(status_of "$(request "${workspace_base}/runs/smoke-run/children" -H "${bearer}")")" 404
expect "o sinal para uma execução que não existe responde 404" \
  "$(status_of "$(post_json "${workspace_base}/runs/smoke-run/signals" signal "${signal_json}" -H "${bearer}")")" 404
expect "a resolução de incidente de uma execução que não existe responde 404" \
  "$(status_of "$(post_json "${workspace_base}/runs/smoke-run/incidents/incident-1/resolutions" resolution \
    "${resolution_json}" -H "${bearer}")")" 404
expect "o sinal sem a Idempotency-Key responde 400" \
  "$(status_of "$(request "${workspace_base}/runs/smoke-run/signals" -X POST -H 'Content-Type: application/json' \
    --data "${signal_json}" -H "${bearer}")")" 400

exit "${failed}"

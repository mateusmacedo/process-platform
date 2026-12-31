#!/usr/bin/env bash
# Smoke da conferência de campo em lote já implantada no Floci (activity-worker,
# access, process e sample-stock): sem token, com o token de cada client de
# máquina (task e run), um lote com valor aceito e recusado, um lote acima do
# teto de valores distintos e a recusa do token de uma pessoa. Na saída, apaga a
# conexão, a pessoa e o workspace.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
run_id="$(date +%s).$$"
readonly run_id
readonly email="check-batch-smoke.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
readonly scope=process-platform-services/connections.check
readonly json_type='Content-Type: application/json'
readonly http_destination="${ACTIVITIES_HTTP_DESTINATION:-http://floci:4566}"
# WHY: produtos do sample-stock; o primeiro existe (200) e o segundo não (404).
readonly known_product=A-10
readonly unknown_product=Z-00
# WHY: um a mais que o teto de valores distintos por lote do activity-worker.
readonly above_ceiling=51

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

batch_url="$(ssm_value activity-worker/api/base-url 2>/dev/null)" ||
  { fail 'o activity-worker não está implantado no Floci (pnpm nx deploy activity-worker)'; exit 1; }
stock_api_id="$(ssm_value sample-stock/api/id 2>/dev/null)" ||
  { fail 'o sample-stock não está implantado no Floci (pnpm nx deploy sample-stock)'; exit 1; }
readonly batch_url stock_api_id
access_url="$(ssm_value access/api/base-url)"
process_url="$(ssm_value process/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
access_table="$(ssm_value access/table/name)"
oauth_url="$(ssm_value platform/cognito-user-pool/oauth-base-url)"
readonly access_url process_url pool_id access_table oauth_url
person_id=""
workspace_id=""
connection_id=""
connection_etag=""
access_token=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

cleanup() {
  if [[ -n "${connection_id}" ]]; then
    curl -sS -o /dev/null --max-time 60 -X DELETE -H "Authorization: Bearer ${access_token}" \
      -H "Idempotency-Key: check-batch-${run_id}-delete" -H "If-Match: ${connection_etag}" \
      "${process_url}/v1/workspaces/${workspace_id}/connections/${connection_id}" || true
  fi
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

# Imprime o access token do client de máquina de um serviço, sem imprimir o segredo.
machine_token() {
  local parameter="$1" secret client_id client_secret
  secret="$(aws_local secretsmanager get-secret-value --secret-id "$(ssm_value "${parameter}/secret-arn")" \
    --query SecretString --output text)"
  client_id="$(jq -r .client_id <<<"${secret}")"
  client_secret="$(jq -r .client_secret <<<"${secret}")"
  curl -sS --max-time 60 "${oauth_url}/oauth2/token" -K <(printf 'user = "%s:%s"\n' "${client_id}" "${client_secret}") \
    -d grant_type=client_credentials -d "scope=${scope}" | jq -r '.access_token // empty'
}

# Faz o pedido com o token da pessoa administradora.
as_admin() {
  local method="$1" url="$2" key="$3"
  shift 3
  request "${url}" -X "${method}" -H "Authorization: Bearer ${access_token}" -H "${json_type}" \
    -H "Idempotency-Key: check-batch-${run_id}-${key}" "$@"
}

require() {
  local label="$1" response="$2" expected="$3"
  expect "${label}" "$(status_of "${response}")" "${expected}"
  [[ "$(status_of "${response}")" == "${expected}" ]] || exit 1
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke lote" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

response="$(as_admin GET "${access_url}/me" me)"
require 'a pessoa descartável entra' "${response}" 200
person_id="$(body_of "${response}" | jq -r .id)"
response="$(as_admin POST "${access_url}/workspaces" workspace --data "{\"name\":\"Smoke lote ${run_id}\"}")"
require 'o workspace é criado' "${response}" 201
workspace_id="$(body_of "${response}" | jq -r .id)"
response="$(as_admin GET "${access_url}/workspaces/${workspace_id}" read)"
require 'o workspace é lido' "${response}" 200
admin_role="$(body_of "${response}" | jq -r '.roles[] | select(.name == "Administrador") | .id')"
response="$(as_admin PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" member \
  --data "{\"roles\":[\"${admin_role}\"]}" -H 'If-Match: "0"')"
require 'a pessoa fica Administradora do workspace' "${response}" 200
response="$(as_admin POST "${process_url}/v1/workspaces/${workspace_id}/connections" connection --data \
  "{\"name\":\"Estoque ${run_id}\",\"type\":\"http\",\"destination\":\"${http_destination}/_aws/execute-api/${stock_api_id}/\$default\"}")"
require 'a conexão com o sample-stock é criada' "${response}" 201
connection_id="$(body_of "${response}" | jq -r .connectionId)"
connection_etag="\"$(body_of "${response}" | jq -r .revision)\""

# Monta o corpo do lote com um item por valor.
batch_of() {
  printf '%s\n' "$@" | jq -R . | jq -sc --arg person "${person_id}" --arg connection "${connection_id}" \
    '{personId: $person, purpose: "deciding",
      items: map({connectionId: $connection, path: "/produtos/{valor}", value: .})}'
}

batches_url="${batch_url}/v1/workspaces/${workspace_id}/field-check-batches"
readonly batches_url
known_batch="$(batch_of "${known_product}" "${unknown_product}" "${known_product}")"
oversized_values=()
for ((index = 1; index <= above_ceiling; index++)); do
  oversized_values+=("P-${index}")
done
oversized_batch="$(batch_of "${oversized_values[@]}")"

response="$(request "${batches_url}" -X POST -H "${json_type}" --data "${known_batch}")"
expect 'sem token, o lote responde 401' "$(status_of "${response}")" 401
response="$(request "${batches_url}" -X POST -H "Authorization: Bearer ${access_token}" \
  -H "${json_type}" --data "${known_batch}")"
expect 'com o token de uma pessoa, o lote responde 403' "$(status_of "${response}")" 403

for caller in task/cognito-client run/field-check-client; do
  token="$(machine_token "${caller}")"
  if [[ -z "${token}" ]]; then
    fail "${caller}: o provedor não deu o token de máquina"
    continue
  fi
  response="$(request "${batches_url}" -X POST -H "Authorization: Bearer ${token}" \
    -H "${json_type}" --data "${known_batch}")"
  expect "${caller}: o lote responde 200" "$(status_of "${response}")" 200
  expect "${caller}: aceito, recusado e aceito, na ordem do pedido" \
    "$(body_of "${response}" | jq -r '[.results[]?.result] | join(",")')" 'accepted,refused,accepted'
  response="$(request "${batches_url}" -X POST -H "Authorization: Bearer ${token}" \
    -H "${json_type}" --data "${oversized_batch}")"
  expect "${caller}: acima do teto, o lote responde 400" "$(status_of "${response}")" 400
  expect "${caller}: o código é too_many_checked_values" \
    "$(body_of "${response}" | jq -r '.error.code // empty')" too_many_checked_values
done

exit "${failed}"

#!/usr/bin/env bash
# Smoke test do access já implantado no Floci (`pnpm nx deploy access`): entra
# com uma pessoa descartável que administra a plataforma e chama a API com o
# access token de verdade: /me, recusa sem token ou com token adulterado e o
# ciclo de um workspace (criar, listar, papel, membro). Na saída, apaga o que
# criou, direto na tabela quando a API não tem exclusão (workspace e pessoa).
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

pool_id="$(aws_local ssm get-parameter --name "/playground/local/${region}/platform/cognito-user-pool/id" \
  --query Parameter.Value --output text)"
readonly pool_id
api_id="$(curl -fsS "${endpoint}/v2/apis" | jq -r '.items[] | select(.name == "local-access") | .apiId')"
readonly api_id
readonly api_url="${endpoint}/_aws/execute-api/${api_id}/\$default"
email="access-smoke.$(date +%s).$$@example.com"
readonly email
readonly password='Smoke-Senha-12345'
workspace_name="Smoke $(date +%s)"
readonly workspace_name
table="$(aws_local ssm get-parameter --name "/playground/local/${region}/access/table/name" \
  --query Parameter.Value --output text)"
readonly table
body="$(mktemp)"
readonly body
access_token=""
person_id=""
workspace_id=""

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

delete_items() {
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_workspace() {
  aws_local dynamodb query --table-name "${table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" | delete_items
}

delete_person() {
  aws_local dynamodb scan --table-name "${table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" | delete_items
  aws_local dynamodb delete-item --table-name "${table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${person_id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  [[ -z "${workspace_id}" || "${workspace_id}" == null ]] || delete_workspace || true
  [[ -z "${person_id}" || "${person_id}" == null ]] || delete_person || true
  rm -f "${body}"
}
trap cleanup EXIT

request() {
  local method="$1" path="$2"
  shift 2
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" "$@" "${api_url}${path}"
}

authorized() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_json() {
  local method="$1" path="$2" json="$3"
  authorized "${method}" "${path}" -H 'Content-Type: application/json' --data "${json}"
}

# Segue o nextCursor de GET /workspaces até a última página e anota quantas
# vezes o workspace criado apareceu e o tamanho da maior página.
list_workspace_pages() {
  local cursor="" page=0 size found
  pages_status=200 times_listed=0 largest_page=0
  while ((page < 100)); do
    pages_status="$(authorized GET "/workspaces${cursor:+?cursor=${cursor}}")"
    [[ "${pages_status}" == 200 ]] || return 0
    size="$(jq '.items | length' "${body}")"
    found="$(jq --arg id "${workspace_id}" '[.items[] | select(.id == $id)] | length' "${body}")"
    times_listed=$((times_listed + found))
    ((size <= largest_page)) || largest_page="${size}"
    cursor="$(jq -r '.nextCursor // empty' "${body}")"
    [[ -n "${cursor}" ]] || return 0
    page=$((page + 1))
  done
}

[[ -n "${api_id}" ]] || { fail "o access não está implantado no Floci (pnpm nx deploy access)"; exit 1; }

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value='Access Smoke' >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins

access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-code-login.sh" "${email}" "${password}" | jq -r .access_token)"

expect "sem token, /me responde 401" "$(request GET /me)" 401
expect "com token adulterado, /me responde 401" "$(request GET /me -H "Authorization: Bearer ${access_token}x")" 401

expect "com o access token, /me responde 200" "$(authorized GET /me)" 200
person_id="$(jq -r .id "${body}")"
expect "o e-mail vem do perfil do provedor" "$(jq -r .email "${body}")" "${email}"
expect "o nome vem do perfil do provedor" "$(jq -r .name "${body}")" "Access Smoke"
expect "o grupo do provedor vira administração da plataforma" "$(jq -r .platformAdmin "${body}")" true

expect "a segunda chamada responde 200" "$(authorized GET /me)" 200
expect "a pessoa mantém o mesmo ID interno" "$(jq -r .id "${body}")" "${person_id}"

expect "o catálogo de permissões responde 200" "$(authorized GET /permissions)" 200
expect "o catálogo tem 17 permissões" "$(jq length "${body}")" 17

expect "buscar pessoas pelo e-mail responde 200" "$(authorized GET "/people?query=${email}")" 200
expect "a busca acha quem já entrou" "$(jq -r '.items[0].id' "${body}")" "${person_id}"
expect "busca em branco responde 400" "$(authorized GET "/people?query=%20")" 400

expect "nome em branco responde 400" "$(send_json POST /workspaces '{"name":" "}')" 400
expect "o erro de validação aponta o campo" "$(jq -r '.error.fields[0].name' "${body}")" name

expect "criar workspace responde 201" "$(send_json POST /workspaces "{\"name\":\"${workspace_name}\"}")" 201
workspace_id="$(jq -r .id "${body}")"
expect "quem administra a plataforma tem todas as permissões" "$(jq '.permissions | length' "${body}")" 17

expect "o /me responde 200 para quem administra a plataforma" "$(authorized GET /me)" 200
expect "o /me traz o workspace a quem administra a plataforma, mesmo sem ser membro" \
  "$(jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 1
expect "no /me, quem administra a plataforma tem todas as permissões no workspace" \
  "$(jq -r --arg id "${workspace_id}" '.workspaces[] | select(.id == $id) | .permissions | length' "${body}")" 17

expect "listar workspaces responde 200" "$(authorized GET /workspaces)" 200
list_workspace_pages
expect "a lista paginada responde 200 em todas as páginas" "${pages_status}" 200
expect "nenhuma página passa de 20 workspaces" "$((largest_page <= 20))" 1
expect "a lista, seguindo o nextCursor, traz o workspace criado uma vez" "${times_listed}" 1
expect "cursor ilegível responde 400" "$(authorized GET '/workspaces?cursor=%25%25%25')" 400
expect "o cursor ilegível é entrada inválida" "$(jq -r .error.code "${body}")" invalid_input

expect "criar papel responde 201" \
  "$(send_json POST "/workspaces/${workspace_id}/roles" '{"name":"Leitura","permissions":["boards:read"]}')" 201
role_id="$(jq -r .id "${body}")"
expect "editar papel responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/roles/${role_id}" \
    '{"name":"Leitura ampla","permissions":["boards:read","tasks:read"]}')" 200
expect "o papel editado guarda as duas permissões" "$(jq '.permissions | length' "${body}")" 2

expect "incluir membro responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${role_id}\"]}")" 200
expect "ver o workspace responde 200" "$(authorized GET "/workspaces/${workspace_id}")" 200
expect "o workspace mostra o membro" "$(jq -r '.members[0].personId' "${body}")" "${person_id}"
expect "o membro vem com o nome do perfil" "$(jq -r '.members[0].name' "${body}")" "Access Smoke"
expect "o /me responde 200 para o membro" "$(authorized GET /me)" 200
expect "o /me traz o workspace de quem é membro" \
  "$(jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 1

expect "remover membro responde 204" "$(authorized DELETE "/workspaces/${workspace_id}/members/${person_id}")" 204
expect "workspace inexistente responde 404" "$(authorized GET "/workspaces/smoke-inexistente")" 404

((failed == 0))

#!/usr/bin/env bash
# Smoke test do access implantado no Floci (com o access-consumer e o run-worker
# da rota workspace.deleted.v1): cada rota da API com o access token de verdade,
# o convite com o e-mail na caixa do SES, a desativação com a renovação recusada
# e a exclusão do workspace até o run-worker. O que cada etapa confere está no
# README do access ("Smoke"). Na saída, apaga o que criou.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${SMOKE_WAIT_SECONDS:-90}"
readonly mail_wait_seconds=40

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local parameter="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${region}/${parameter}" --query Parameter.Value --output text
}

pool_id="$(ssm_value platform/cognito-user-pool/id)"
readonly pool_id
client_id="$(ssm_value backoffice/cognito-client/id)"
readonly client_id
api_url="$(ssm_value access/api/base-url 2>/dev/null)" || api_url=""
readonly api_url
suffix="$(date +%s).$$"
readonly suffix
readonly email="access-smoke.${suffix}@example.com"
readonly created_email="access-smoke-person.${suffix}@example.com"
readonly invited_email="access-smoke-invite.${suffix}@example.com"
readonly password='Smoke-Senha-12345'
readonly first_revision='If-Match: "1"'
readonly workspace_name="Smoke ${suffix}"
table="$(ssm_value access/table/name)"
readonly table
inbox_url="$(ssm_value run/inbox-queue/url)"
readonly inbox_url
dlq_url="$(ssm_value run/inbox-dlq/url)"
readonly dlq_url
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
access_token=""
person_id=""
workspace_id=""
created_id=""
invited_id=""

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

error_code() {
  jq -r '.error.code // empty' "${body}"
}

delete_items() {
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

# NOTE: a exclusão é lógica, então os itens do workspace continuam na tabela; o
# item da outbox mora fora da partição do workspace (WS#<id>#OUTBOX#<eventId>).
delete_workspace() {
  aws_local dynamodb query --table-name "${table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" | delete_items
  aws_local dynamodb scan --table-name "${table}" --filter-expression 'begins_with(pk, :outbox)' \
    --expression-attribute-values "{\":outbox\":{\"S\":\"WS#${workspace_id}#OUTBOX#\"}}" | delete_items
}

# NOTE: os vínculos de identidade e de e-mail ficam fora da partição da pessoa
# (sk LINK, com o personId), por isso a varredura além da consulta.
delete_person() {
  local id="$1"
  [[ -n "${id}" && "${id}" != null ]] || return 0
  aws_local dynamodb query --table-name "${table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"PERSON#${id}\"}}" | delete_items
  aws_local dynamodb scan --table-name "${table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${id}\"},\":link\":{\"S\":\"LINK\"}}" | delete_items
}

cleanup() {
  local address
  for address in "${email}" "${created_email}" "${invited_email}"; do
    aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${address}" >/dev/null 2>&1 || true
  done
  [[ -z "${workspace_id}" || "${workspace_id}" == null ]] || delete_workspace || true
  delete_person "${person_id}" || true
  delete_person "${created_id}" || true
  delete_person "${invited_id}" || true
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

request() {
  local method="$1" path="$2"
  shift 2
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" "$@" "${api_url}${path}"
}

authorized_as() {
  local token="$1" method="$2" path="$3"
  shift 3
  request "${method}" "${path}" -H "Authorization: Bearer ${token}" "$@"
}

authorized() {
  authorized_as "${access_token}" "$@"
}

# WHY: a busca lê a tabela em partes e devolve o cursor enquanto não chega ao fim;
# com a tabela cheia, a pessoa pode não estar na primeira resposta.
search_person() {
  local query="$1" field="$2" cursor="" found=""
  while :; do
    authorized GET "/people?query=${query}${cursor:+&cursor=${cursor}}" >/dev/null
    found="$(jq -r --arg field "${field}" '.items[0][$field] | values' "${body}")"
    cursor="$(jq -r '.nextCursor // empty | @uri' "${body}")"
    [[ -z "${found}" && -n "${cursor}" ]] || break
  done
  printf '%s' "${found}"
}

# WHY: o access exige a chave em toda gravação; cada pedido novo leva um nome
# próprio, e só o caso que prova a repetição reusa o nome.
write() {
  local method="$1" path="$2" key="$3"
  shift 3
  authorized "${method}" "${path}" -H "Idempotency-Key: access-smoke-${suffix}-${key}" "$@"
}

send_json() {
  local method="$1" path="$2" key="$3" json="$4"
  shift 4
  write "${method}" "${path}" "${key}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

# WHY: toda rota que altera ou remove um registro do espaço exige a revisão lida no If-Match.
if_match_of() {
  local path="$1" filter="$2"
  authorized GET "${path}" >/dev/null
  printf 'If-Match: "%s"' "$(jq -r "${filter}" "${body}")"
}

agent_registration() {
  local name="$1" supervisor="$2"
  jq -nc --arg name "${name}" --arg supervisor "${supervisor}" '{name: $name, supervisorId: $supervisor,
    profile: {name: "purpose-triage", version: 1}, provider: "anthropic",
    reads: ["justification"], writes: ["purpose", "evidence"], actions: ["contribute"]}'
}

# NOTE: quem ainda não participa do espaço não tem registro, e a revisão dele é "0".
member_if_match() {
  local path="$1"
  if [[ "$(authorized GET "${path}")" == 404 ]]; then
    printf 'If-Match: "0"'
  else
    printf 'If-Match: "%s"' "$(jq -r .revision "${body}")"
  fi
}

login() {
  local username="$1"
  bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${username}" "${password}"
}

# WHY: o segredo do client e o refresh token vão ao curl pela entrada padrão, e
# não pela linha de comando, para não aparecer na lista de processos nem no log.
renew_status() {
  local refresh_token="$1" secret
  secret="$(aws_local secretsmanager get-secret-value \
    --secret-id "$(ssm_value backoffice/cognito-client/secret-arn)" \
    --query SecretString --output text | jq -r .client_secret)"
  CLIENT_ID="${client_id}" CLIENT_SECRET="${secret}" REFRESH_TOKEN="${refresh_token}" \
    jq -nc '{ClientId: env.CLIENT_ID, ClientSecret: env.CLIENT_SECRET, RefreshToken: env.REFRESH_TOKEN}' |
    curl -sS -o /dev/null -w '%{http_code}' --max-time 30 --data-binary @- \
      -H 'Content-Type: application/x-amz-json-1.1' \
      -H 'X-Amz-Target: AWSCognitoIdentityProviderService.GetTokensFromRefreshToken' "${endpoint}/"
}

with_permanent_password() {
  local username="$1"
  aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${username}" \
    --password "${password}" --permanent
}

# WHY: cada renomeação lê a versão e grava com a condição dela; quem perde a
# disputa responde 409, e nenhuma pode virar 500.
concurrent_renames() {
  local n read_revision
  read_revision="$(if_match_of "/workspaces/${workspace_id}" .revision)"
  for n in 1 2 3 4 5; do
    curl -sS -o /dev/null -w '%{http_code}\n' --max-time 60 -X PATCH -H "Authorization: Bearer ${access_token}" \
      -H "Idempotency-Key: access-smoke-${suffix}-race-${n}" -H "${read_revision}" \
      -H 'Content-Type: application/json' --data "{\"name\":\"${workspace_name} disputa ${n}\"}" \
      "${api_url}/workspaces/${workspace_id}" &
  done
  wait
}

workspace_version() {
  aws_local dynamodb get-item --table-name "${table}" --consistent-read \
    --key "{\"pk\":{\"S\":\"WORKSPACE#${workspace_id}\"},\"sk\":{\"S\":\"META\"}}" |
    jq -r '.Item.version.N // "0"'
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

wait_until() {
  local limit="$1"
  shift
  local deadline=$((SECONDS + limit))
  until "$@"; do
    ((SECONDS < deadline)) || return 1
    sleep 1
  done
}

invitation_mail_arrived() {
  local subject="$1"
  curl -fsS "${endpoint}/_aws/ses" | jq -e --arg to "${invited_email}" --arg user "Your username is ${subject}" \
    '[.messages[] | select((.Destination.ToAddresses // []) | index($to))
      | select((.Body.text_part // .Body.html_part // "") | contains($user))] | length > 0' >/dev/null
}

outbox_item() {
  aws_local dynamodb scan --table-name "${table}" --consistent-read \
    --filter-expression 'workspaceId = :ws AND #type = :type' --expression-attribute-names '{"#type":"type"}' \
    --expression-attribute-values "{\":ws\":{\"S\":\"${workspace_id}\"},\":type\":{\"S\":\"workspace.deleted.v1\"}}" |
    jq -c '.Items[0] // empty'
}

outbox_published() {
  local item
  item="$(outbox_item)"
  [[ -n "${item}" ]] && jq -e '.gsi3pk == null' <<<"${item}" >/dev/null
}

worker_log_group() {
  aws_local ecs describe-task-definition --task-definition run-worker \
    --query 'taskDefinition.containerDefinitions[0].logConfiguration.options."awslogs-group"' --output text
}

worker_handled_deletion() {
  worker_line="$(aws_local logs filter-log-events --log-group-name "${log_group}" --start-time "${deleted_at_ms}" |
    jq -r --arg ws "workspaceId=${workspace_id}" \
      '.events[].message | (fromjson? // {message: .}) | (.message // "") | select(contains($ws))' | head -n 1)"
  [[ -n "${worker_line}" ]]
}

queue_depth() {
  local queue_url="$1"
  aws_local sqs get-queue-attributes --queue-url "${queue_url}" \
    --attribute-names ApproximateNumberOfMessages ApproximateNumberOfMessagesNotVisible |
    jq -r '.Attributes | (.ApproximateNumberOfMessages | tonumber) + (.ApproximateNumberOfMessagesNotVisible | tonumber)'
}

inbox_empty() {
  [[ "$(queue_depth "${inbox_url}")" == 0 ]]
}

[[ -n "${api_url}" ]] || { fail "o access não está no ar no Floci (pnpm nx docker:run access)"; exit 1; }

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value='Access Smoke' >/dev/null
with_permanent_password "${email}"
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins

access_token="$(login "${email}" | jq -r .access_token)"

expect "sem token, /me responde 401" "$(request GET /me)" 401
expect "com token adulterado, /me responde 401" "$(request GET /me -H "Authorization: Bearer ${access_token}x")" 401

expect "com o access token, /me responde 200" "$(authorized GET /me)" 200
person_id="$(jq -r .id "${body}")"
expect "o e-mail vem do perfil do provedor" "$(jq -r .email "${body}")" "${email}"
expect "o nome vem do perfil do provedor" "$(jq -r .name "${body}")" "Access Smoke"
expect "o grupo do provedor vira administração da plataforma" "$(jq -r .platformAdmin "${body}")" true

expect "a segunda chamada responde 200" "$(authorized GET /me)" 200
expect "a pessoa mantém o mesmo ID interno" "$(jq -r .id "${body}")" "${person_id}"

expect "com o claim de grupos da Lambda, GET /platform-admins responde 200" "$(authorized GET /platform-admins)" 200
expect "a lista de quem administra a plataforma traz a pessoa do smoke" \
  "$(jq -r --arg id "${person_id}" '[.items[] | select(.id == $id)] | length' "${body}")" 1

expect "o catálogo de permissões responde 200" "$(authorized GET /permissions)" 200
expect "o catálogo tem 20 permissões" "$(jq length "${body}")" 20

expect "buscar pessoas pelo e-mail responde 200" "$(authorized GET "/people?query=${email}")" 200
expect "a busca acha quem já entrou" "$(search_person "${email}" id)" "${person_id}"
expect "busca em branco responde 400" "$(authorized GET "/people?query=%20")" 400

expect "nome em branco responde 400" "$(send_json POST /workspaces blank-name '{"name":" "}')" 400
expect "o erro de validação aponta o campo" "$(jq -r '.error.fields[0].name' "${body}")" name

expect "criar workspace responde 201" "$(send_json POST /workspaces workspace "{\"name\":\"${workspace_name}\"}")" 201
workspace_id="$(jq -r .id "${body}")"
expect "quem administra a plataforma tem todas as permissões" "$(jq '.permissions | length' "${body}")" 20
expect "repetir a criação com a mesma chave responde 201" \
  "$(send_json POST /workspaces workspace "{\"name\":\"${workspace_name}\"}")" 201
expect "a repetição devolve o mesmo workspace, sem criar outro" "$(jq -r .id "${body}")" "${workspace_id}"

expect "o /me responde 200 para quem administra a plataforma" "$(authorized GET /me)" 200
expect "o /me traz o workspace a quem administra a plataforma, mesmo sem ser membro" \
  "$(jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 1
expect "no /me, quem administra a plataforma tem todas as permissões no workspace" \
  "$(jq -r --arg id "${workspace_id}" '.workspaces[] | select(.id == $id) | .permissions | length' "${body}")" 20

expect "listar workspaces responde 200" "$(authorized GET /workspaces)" 200
list_workspace_pages
expect "a lista paginada responde 200 em todas as páginas" "${pages_status}" 200
expect "nenhuma página passa de 20 workspaces" "$((largest_page <= 20))" 1
expect "a lista, seguindo o nextCursor, traz o workspace criado uma vez" "${times_listed}" 1
expect "cursor ilegível responde 400" "$(authorized GET '/workspaces?cursor=%25%25%25')" 400
expect "o cursor ilegível é entrada inválida" "$(error_code)" invalid_input

version_before="$(workspace_version)"
expect "renomear o workspace responde 200" \
  "$(send_json PATCH "/workspaces/${workspace_id}" rename "{\"name\":\"${workspace_name} renomeado\"}" -H "$(if_match_of "/workspaces/${workspace_id}" .revision)")" 200
expect "o workspace volta com o nome novo" "$(jq -r .name "${body}")" "${workspace_name} renomeado"
expect "a renomeação sobe a versão do item, a da gravação condicional" "$(workspace_version)" "$((version_before + 1))"
expect "ver o workspace mostra o nome novo" "$(authorized GET "/workspaces/${workspace_id}" >/dev/null; jq -r .name "${body}")" \
  "${workspace_name} renomeado"
expect "renomear sem If-Match responde 428" \
  "$(send_json PATCH "/workspaces/${workspace_id}" rename-without-revision '{"name":"Sem revisão"}')" 428
expect "renomear sobre uma revisão velha responde 412" \
  "$(send_json PATCH "/workspaces/${workspace_id}" rename-stale '{"name":"Revisão velha"}' -H 'If-Match: "0"')" 412
expect "renomear com nome em branco responde 400" "$(send_json PATCH "/workspaces/${workspace_id}" rename-blank '{"name":" "}' -H "$(if_match_of "/workspaces/${workspace_id}" .revision)")" 400
expect "renomear workspace inexistente responde 404" \
  "$(send_json PATCH /workspaces/smoke-inexistente rename-missing '{"name":"Qualquer"}' -H "${first_revision}")" 404

concurrent_statuses="$(concurrent_renames)"
expect "renomeações simultâneas sobre a mesma revisão respondem só 200 ou 412" \
  "$(grep -cvE '^(200|412)$' <<<"${concurrent_statuses}" || true)" 0
expect "ao menos uma renomeação simultânea grava" "$(($(grep -c '^200$' <<<"${concurrent_statuses}") >= 1))" 1
ok "renomeações simultâneas: $(grep -c '^200$' <<<"${concurrent_statuses}") com 200 e $(grep -c '^412$' <<<"${concurrent_statuses}" || true) com 412"

expect "criar papel responde 201" \
  "$(send_json POST "/workspaces/${workspace_id}/roles" role '{"name":"Leitura","permissions":["boards:read"]}')" 201
role_id="$(jq -r .id "${body}")"
expect "editar papel responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/roles/${role_id}" role-edit \
    '{"name":"Leitura ampla","permissions":["boards:read","tasks:read"]}' -H "$(if_match_of "/workspaces/${workspace_id}" ".roles[] | select(.id == \"${role_id}\") | .revision")")" 200
expect "o papel editado guarda as duas permissões" "$(jq '.permissions | length' "${body}")" 2

expect "incluir membro responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/members/${person_id}" member "{\"roles\":[\"${role_id}\"]}" -H "$(member_if_match "/workspaces/${workspace_id}/members/${person_id}")")" 200
expect "ver o workspace responde 200" "$(authorized GET "/workspaces/${workspace_id}")" 200
expect "o workspace mostra o membro" "$(jq -r '.members[0].personId' "${body}")" "${person_id}"
expect "o membro vem com o nome do perfil" "$(jq -r '.members[0].name' "${body}")" "Access Smoke"
admin_role_id="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
expect "o /me responde 200 para o membro" "$(authorized GET /me)" 200
expect "o /me traz o workspace de quem é membro" \
  "$(jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 1

expect "excluir papel em uso responde 409" "$(write DELETE "/workspaces/${workspace_id}/roles/${role_id}" role-in-use-delete -H "$(if_match_of "/workspaces/${workspace_id}" ".roles[] | select(.id == \"${role_id}\") | .revision")")" 409
expect "o 409 do papel em uso é role_in_use" "$(error_code)" role_in_use
expect "excluir o último papel que administra papéis responde 409" \
  "$(write DELETE "/workspaces/${workspace_id}/roles/${admin_role_id}" last-admin-role-delete -H "$(if_match_of "/workspaces/${workspace_id}" ".roles[] | select(.id == \"${admin_role_id}\") | .revision")")" 409
expect "o 409 do último papel que administra papéis é last_admin_role" "$(error_code)" last_admin_role
expect "tirar roles:manage do último papel que administra papéis responde 409" \
  "$(send_json PUT "/workspaces/${workspace_id}/roles/${admin_role_id}" last-admin-role-edit \
    '{"name":"Administrador","permissions":["boards:read"]}' -H "$(if_match_of "/workspaces/${workspace_id}" ".roles[] | select(.id == \"${admin_role_id}\") | .revision")")" 409
expect "o 409 da edição do último papel que administra papéis é last_admin_role" "$(error_code)" last_admin_role
expect "criar papel descartável responde 201" \
  "$(send_json POST "/workspaces/${workspace_id}/roles" spare-role '{"name":"Descartável","permissions":["tasks:read"]}')" 201
spare_role_id="$(jq -r .id "${body}")"
expect "excluir papel sem uso responde 204" "$(write DELETE "/workspaces/${workspace_id}/roles/${spare_role_id}" spare-role-delete -H "$(if_match_of "/workspaces/${workspace_id}" ".roles[] | select(.id == \"${spare_role_id}\") | .revision")")" 204
expect "o papel excluído sai do workspace" "$(authorized GET "/workspaces/${workspace_id}" >/dev/null
jq -r --arg id "${spare_role_id}" '[.roles[] | select(.id == $id)] | length' "${body}")" 0
expect "excluir de novo o mesmo papel responde 404" \
  "$(write DELETE "/workspaces/${workspace_id}/roles/${spare_role_id}" spare-role-delete-again -H "${first_revision}")" 404

expect "convite com e-mail inválido responde 400" \
  "$(send_json POST "/workspaces/${workspace_id}/invitations" invite-bad-email "{\"email\":\"sem-arroba\",\"roleId\":\"${role_id}\"}")" 400
expect "convidar pessoa nova responde 201" \
  "$(send_json POST "/workspaces/${workspace_id}/invitations" invite \
    "{\"email\":\"${invited_email}\",\"name\":\"Convite Smoke\",\"roleId\":\"${role_id}\"}")" 201
invited_id="$(jq -r .personId "${body}")"
expect "o convite fica pendente até o primeiro login" "$(jq -r .status "${body}")" pending
expect "o convite registra quando foi feito" "$(jq -r '.invitedAt != null' "${body}")" true
expect "convidar de novo a mesma pessoa responde 409" \
  "$(send_json POST "/workspaces/${workspace_id}/invitations" invite-again "{\"email\":\"${invited_email}\",\"roleId\":\"${role_id}\"}")" 409
expect "o 409 do convite repetido é already_member" "$(error_code)" already_member
invited_subject="$(aws_local cognito-idp admin-get-user --user-pool-id "${pool_id}" --username "${invited_email}" |
  jq -r '.UserAttributes[] | select(.Name == "sub") | .Value')"
mail_started="${SECONDS}"
if wait_until "${mail_wait_seconds}" invitation_mail_arrived "${invited_subject}"; then
  ok "o e-mail do convite chegou à caixa do SES em $((SECONDS - mail_started)) s, com o usuário do provedor"
else
  fail "o e-mail do convite não chegou à caixa do SES em ${mail_wait_seconds} s"
fi
with_permanent_password "${invited_email}"
invited_token="$(login "${invited_email}" | jq -r .access_token)"
expect "no primeiro login, o /me do convidado responde 200" "$(authorized_as "${invited_token}" GET /me)" 200
expect "o primeiro login ativa o vínculo: o workspace aparece no /me" \
  "$(jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 1
expect "o membro convidado fica ativo" "$(authorized GET "/workspaces/${workspace_id}/members/${invited_id}" >/dev/null
jq -r .status "${body}")" active

expect "criar pessoa responde 201" \
  "$(send_json POST /people person "{\"email\":\"${created_email}\",\"name\":\"Pessoa Smoke\"}")" 201
created_id="$(jq -r .id "${body}")"
expect "a pessoa criada nasce ativa" "$(jq -r .active "${body}")" true
expect "criar de novo a mesma pessoa responde 409" \
  "$(send_json POST /people person-again "{\"email\":\"${created_email}\",\"name\":\"Pessoa Smoke\"}")" 409
expect "o 409 da pessoa repetida é identity_exists" "$(error_code)" identity_exists
expect "a busca acha a pessoa criada" "$(search_person "${created_email}" id)" "${created_id}"

expect "conceder a administração da plataforma responde 204" "$(write PUT "/platform-admins/${created_id}" grant-admin)" 204
expect "a pessoa aparece entre quem administra a plataforma" "$(authorized GET /platform-admins >/dev/null
jq -r --arg id "${created_id}" '[.items[] | select(.id == $id)] | length' "${body}")" 1
expect "retirar a administração de quem não é o último responde 204" \
  "$(write DELETE "/platform-admins/${created_id}" revoke-admin)" 204
expect "a pessoa sai da lista de quem administra a plataforma" "$(authorized GET /platform-admins >/dev/null
jq -r --arg id "${created_id}" '[.items[] | select(.id == $id)] | length' "${body}")" 0
group_size="$(aws_local cognito-idp list-users-in-group --user-pool-id "${pool_id}" --group-name platform-admins |
  jq '.Users | length')"
if ((group_size == 1)); then
  expect "retirar a última pessoa que administra a plataforma responde 409" \
    "$(write DELETE "/platform-admins/${person_id}" revoke-last-admin)" 409
  expect "o 409 da última pessoa é last_platform_admin" "$(error_code)" last_platform_admin
else
  ok "pulado: 409 last_platform_admin (o grupo tem ${group_size} pessoas; o smoke não tira as outras)"
fi

with_permanent_password "${created_email}"
login "${created_email}" >"${work_dir}/created-tokens.json"
created_token="$(jq -r .access_token "${work_dir}/created-tokens.json")"
expect "a pessoa criada entra e o /me responde 200" "$(authorized_as "${created_token}" GET /me)" 200
expect "a renovação da sessão funciona antes de desativar" \
  "$(renew_status "$(jq -r .refresh_token "${work_dir}/created-tokens.json")")" 200
login "${created_email}" >"${work_dir}/created-tokens.json"
created_token="$(jq -r .access_token "${work_dir}/created-tokens.json")"
expect "desativar a pessoa responde 204" "$(write POST "/people/${created_id}/deactivation" deactivate)" 204
expect "desativar de novo responde 409" "$(write POST "/people/${created_id}/deactivation" deactivate-again)" 409
expect "o 409 da segunda desativação é already_inactive" "$(error_code)" already_inactive
expect "a busca mostra a pessoa inativa" "$(search_person "${created_email}" active)" false
expect "o access token de antes segue válido, e a pessoa desativada é recusada (403)" \
  "$(authorized_as "${created_token}" GET /me)" 403
expect "a renovação da sessão é recusada depois de desativar" \
  "$(renew_status "$(jq -r .refresh_token "${work_dir}/created-tokens.json")")" 400
expect "a pessoa desativada não entra de novo" "$(login "${created_email}" >/dev/null 2>&1 && echo entrou || echo recusada)" \
  recusada
expect "reativar a pessoa responde 204" "$(write POST "/people/${created_id}/reactivation" reactivate)" 204
expect "reativar de novo responde 409" "$(write POST "/people/${created_id}/reactivation" reactivate-again)" 409
expect "o 409 da segunda reativação é already_active" "$(error_code)" already_active
created_token="$(login "${created_email}" | jq -r .access_token)"
expect "a pessoa reativada entra e o /me responde 200" "$(authorized_as "${created_token}" GET /me)" 200

expect "criar agrupamento responde 201" \
  "$(send_json POST "/workspaces/${workspace_id}/groups" group \
    "{\"kind\":\"group\",\"name\":\"Vendas\",\"members\":[\"${person_id}\"]}")" 201
group_id="$(jq -r .id "${body}")"
expect "repetir o nome no mesmo tipo responde 409" \
  "$(send_json POST "/workspaces/${workspace_id}/groups" group-same-name '{"kind":"group","name":"VENDAS","members":[]}')" 409
expect "o 409 do nome repetido é group_name_taken" "$(error_code)" group_name_taken
expect "agrupamento com quem não participa do workspace responde 400" \
  "$(send_json POST "/workspaces/${workspace_id}/groups" group-outsider \
    '{"kind":"unit","name":"Filial","members":["smoke-inexistente"]}')" 400
expect "alterar o agrupamento responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/groups/${group_id}" group-edit \
    "{\"name\":\"Comercial\",\"members\":[\"${person_id}\",\"${invited_id}\"]}" -H "$(if_match_of "/workspaces/${workspace_id}" ".groups[] | select(.id == \"${group_id}\") | .revision")")" 200
expect "o agrupamento alterado tem as duas pessoas" "$(jq '.members | length' "${body}")" 2
expect "trocar os atributos do membro responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/members/${person_id}/attributes" attributes '{"attributes":{"regiao":"Sul"}}' -H "$(member_if_match "/workspaces/${workspace_id}/members/${person_id}")")" 200
expect "atributo fora do formato responde 400" \
  "$(send_json PUT "/workspaces/${workspace_id}/members/${person_id}/attributes" attributes-bad '{"attributes":{"Região":"Sul"}}' -H "$(member_if_match "/workspaces/${workspace_id}/members/${person_id}")")" 400
expect "o membro traz o agrupamento e o atributo" \
  "$(authorized GET "/workspaces/${workspace_id}/members/${person_id}" >/dev/null
  jq -r '"\(.groups[0].kind) \(.groups[0].id) \(.attributes.regiao)"' "${body}")" "group ${group_id} Sul"

agents="/workspaces/${workspace_id}/agents"
expect "o catálogo de perfis de agente responde 200" "$(authorized GET /agent-profiles)" 200
expect "o catálogo traz a triagem de finalidade" "$(jq -r '.items[0].name' "${body}")" purpose-triage
expect "cadastrar o agente responde 201" \
  "$(send_json POST "${agents}" agent "$(agent_registration Triador "${person_id}")")" 201
agent_id="$(jq -r .id "${body}")"
expect "o agente nasce ativo, com a supervisora ativa" "$(jq -r '"\(.status) \(.supervisorStatus)"' "${body}")" \
  "active active"
expect "repetir o nome do agente responde 409" \
  "$(send_json POST "${agents}" agent-same-name "$(agent_registration TRIADOR "${person_id}")")" 409
expect "o 409 do nome repetido é agent_name_taken" "$(error_code)" agent_name_taken
expect "remover quem supervisiona o agente responde 409" \
  "$(write DELETE "/workspaces/${workspace_id}/members/${person_id}" supervisor-removal -H "$(member_if_match "/workspaces/${workspace_id}/members/${person_id}")")" 409
expect "o 409 da supervisora é supervisor_in_use" "$(error_code)" supervisor_in_use
expect "alterar o agente e a supervisora responde 200" \
  "$(send_json PUT "${agents}/${agent_id}" agent-edit "$(agent_registration Revisor "${invited_id}")" -H "${first_revision}")" 200
expect "alterar o agente com a revisão velha responde 412" \
  "$(send_json PUT "${agents}/${agent_id}" agent-stale "$(agent_registration Triador "${invited_id}")" -H "${first_revision}")" 412
expect "quem só participa lista os agentes" "$(authorized_as "${invited_token}" GET "${agents}")" 200
expect "a lista traz o agente e a situação da supervisora" \
  "$(jq -r '.items[] | "\(.name) \(.supervisorStatus)"' "${body}")" "Revisor active"
expect "quem só participa não vê o cadastro completo" \
  "$(authorized_as "${invited_token}" GET "${agents}/${agent_id}")" 403
expect "a chave dos agentes nasce desligada" \
  "$(authorized GET "/workspaces/${workspace_id}/agent-operators" >/dev/null
  jq -r '"\(.enabled) \(.revision)"' "${body}")" "false 0"
expect "ligar os agentes do espaço responde 200" \
  "$(send_json PUT "/workspaces/${workspace_id}/agent-operators" agent-operators '{"enabled":true}' -H 'If-Match: "0"')" 200

expect "remover membro responde 204" "$(write DELETE "/workspaces/${workspace_id}/members/${person_id}" member-removal -H "$(member_if_match "/workspaces/${workspace_id}/members/${person_id}")")" 204
expect "quem saiu do workspace saiu do agrupamento" "$(authorized GET "/workspaces/${workspace_id}" >/dev/null
jq -r '.groups[0].members | join(",")' "${body}")" "${invited_id}"
expect "excluir o agrupamento responde 204" "$(write DELETE "/workspaces/${workspace_id}/groups/${group_id}" group-delete -H "$(if_match_of "/workspaces/${workspace_id}" ".groups[] | select(.id == \"${group_id}\") | .revision")")" 204
expect "excluir de novo o mesmo agrupamento responde 404" \
  "$(write DELETE "/workspaces/${workspace_id}/groups/${group_id}" group-delete-again -H "${first_revision}")" 404
expect "workspace inexistente responde 404" "$(authorized GET "/workspaces/smoke-inexistente")" 404

log_group="$(worker_log_group)"
dlq_before="$(queue_depth "${dlq_url}")"
deleted_at_ms="$((($(date +%s) - 5) * 1000))"
expect "excluir o workspace responde 204" "$(write DELETE "/workspaces/${workspace_id}" workspace-delete -H "$(if_match_of "/workspaces/${workspace_id}" .revision)")" 204
expect "o workspace excluído responde 404" "$(authorized GET "/workspaces/${workspace_id}")" 404
expect "excluir de novo responde 404" "$(write DELETE "/workspaces/${workspace_id}" workspace-delete-again -H "${first_revision}")" 404
expect "renomear o workspace excluído responde 404" \
  "$(send_json PATCH "/workspaces/${workspace_id}" rename-deleted '{"name":"Depois de excluir"}' -H "${first_revision}")" 404
list_workspace_pages
expect "o workspace excluído sai da lista" "${times_listed}" 0
expect "o workspace excluído sai do /me do convidado" "$(authorized_as "${invited_token}" GET /me >/dev/null
jq -r --arg id "${workspace_id}" '[.workspaces[] | select(.id == $id)] | length' "${body}")" 0

published_started="${SECONDS}"
if wait_until "${wait_seconds}" outbox_published; then
  ok "o access-consumer publicou o workspace.deleted.v1 em $((SECONDS - published_started)) s (item fora do gsi3)"
else
  fail "o item workspace.deleted.v1 não saiu do gsi3 em ${wait_seconds} s: $(outbox_item | jq -c '{gsi3pk, rejectedAt}')"
fi
item="$(outbox_item)"
expect "o esquema aceitou a mensagem (sem rejectedAt)" "$(jq -r '.rejectedAt == null' <<<"${item}")" true
expect "a mensagem leva o workspace no corpo" "$(jq -r '.body.S | fromjson | .workspaceId' <<<"${item}")" "${workspace_id}"
expect "a mensagem leva quem excluiu" "$(jq -r '.actor.S' <<<"${item}")" "${person_id}"

worker_line=""
if wait_until "${wait_seconds}" worker_handled_deletion; then
  ok "o run-worker tratou a exclusão: ${worker_line}"
else
  fail "o run-worker não registrou a exclusão do workspace ${workspace_id} em ${wait_seconds} s (${log_group})"
fi
if wait_until 40 inbox_empty; then
  ok "a run-inbox ficou vazia"
else
  fail "a run-inbox ainda tem $(queue_depth "${inbox_url}") mensagens"
fi
expect "nenhuma mensagem nova na DLQ da run-inbox" "$(queue_depth "${dlq_url}")" "${dlq_before}"

((failed == 0))

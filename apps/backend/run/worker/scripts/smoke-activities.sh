#!/usr/bin/env bash
# Smoke das atividades automáticas no Floci (ADR 0044; o que confere está no
# README do run): http.request.v1 no próprio Floci e email.send.v1,
# numa execução iniciada pelo vínculo do quadro. Na saída, apaga o que criou,
# menos as mensagens da caixa do SES.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${ACTIVITIES_WAIT_SECONDS:-120}"
readonly http_destination="${ACTIVITIES_HTTP_DESTINATION:-http://floci:4566}"
readonly http_path='/_floci/health'
readonly health_marker='"status":"UP"'
run_id="$(date +%s).$$"
readonly run_id
readonly email="run-activities.${run_id}@example.com"
readonly password='Atividades-Senha-12345'
readonly reply_to="respostas.${run_id}@example.com"
readonly recipient="destino.${run_id}@example.com"
readonly subject="Smoke das atividades ${run_id}"
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local parameter="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${region}/${parameter}" --query Parameter.Value --output text
}

ok() { printf 'ok     %s\n' "$1"; }
fail() {
  printf 'FALHA  %s\n' "$1"
  exit 1
}

access_url="$(ssm_value access/api/base-url)"
process_url="$(ssm_value process/api/base-url)"
board_url="$(ssm_value board/api/base-url)"
run_url="$(ssm_value run/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
access_table="$(ssm_value access/table/name)"
process_table="$(ssm_value process/table/name)"
board_table="$(ssm_value board/table/name)"
run_table="$(ssm_value run/table/name)"
activity_table="$(ssm_value activity-worker/table/name)"
drafts_bucket="$(ssm_value process/drafts-bucket/name)"
sender="$(ssm_value platform/ses/sender-address)"
readonly access_url process_url board_url run_url pool_id
readonly access_table process_table board_table run_table activity_table drafts_bucket sender
access_token=""
person_id=""
workspace_id=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_workspace_items() {
  local table="$1"
  aws_local dynamodb scan --table-name "${table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" | delete_items "${table}"
}

# WHY: a tabela do activity-worker tem as chaves PK e SK em maiúsculas, e o
# workspace aparece no meio delas (EFFECT#<ws>/..., CONN#<ws>#..., RATE#<ws>#...).
delete_activity_items() {
  aws_local dynamodb scan --table-name "${activity_table}" --consistent-read --projection-expression 'PK, SK' \
    --filter-expression 'contains(PK, :workspace)' \
    --expression-attribute-values "{\":workspace\":{\"S\":\"${workspace_id}\"}}" |
    jq -c '.Items[] | {PK, SK}' | while read -r key; do
      aws_local dynamodb delete-item --table-name "${activity_table}" --key "${key}" >/dev/null
    done
}

# WHY: cada gravação de revisão deixa um objeto no bucket versionado; só apagar
# cada versão e cada marcador de exclusão o esvazia.
delete_draft_versions() {
  aws_local s3api list-object-versions --bucket "${drafts_bucket}" --prefix "${workspace_id}/" |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws_local s3api delete-object --bucket "${drafts_bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

# A pessoa no access: o perfil e o vínculo com o provedor; o membro sai com o workspace.
delete_person() {
  [[ -n "${person_id}" && "${person_id}" != null ]] || return 0
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}" || true
  aws_local dynamodb delete-item --table-name "${access_table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${person_id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null || true
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    for table in "${process_table}" "${board_table}" "${run_table}"; do
      delete_workspace_items "${table}" || true
    done
    delete_activity_items || true
    delete_draft_versions || true
    aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
      --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" |
      delete_items "${access_table}" || true
  fi
  delete_person
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# Faz o pedido com o token de quem montou o smoke, grava o corpo e imprime o status.
request() {
  local method="$1" url="$2"
  shift 2
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' \
    -H "Authorization: Bearer ${access_token}" "$@" "${url}"
}

# O pedido que precisa dar o status esperado; a prova para se não der.
# WHY: o 5xx de estouro de tempo no Floci é transitório; só se repete o que é
# seguro (leitura, ou escrita com a chave de idempotência), uma vez, com aviso.
call() {
  local expected="$1" method="$2" url="$3"
  shift 3
  local status
  status="$(request "${method}" "${url}" "$@")"
  if [[ "${status}" == 5?? ]] && [[ "${method}" == GET || "$*" == *Idempotency-Key* ]]; then
    printf 'aviso  %s %s respondeu %s; repetido uma vez\n' "${method}" "${url}" "${status}"
    sleep 2
    status="$(request "${method}" "${url}" "$@")"
  fi
  [[ "${status}" == "${expected}" ]] || fail "${method} ${url}: esperado ${expected}, veio ${status}: $(head -c 300 "${body}")"
}

send_json() {
  local expected="$1" method="$2" url="$3" json="$4"
  shift 4
  call "${expected}" "${method}" "${url}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

# Toda escrita do board exige a chave de idempotência.
command_json() {
  local expected="$1" method="$2" url="$3" key="$4" json="$5"
  send_json "${expected}" "${method}" "${url}" "${json}" -H "Idempotency-Key: activities-${run_id}-${key}"
}

# Repete a conferência (uma função) até ela passar ou o prazo acabar; no prazo, mostra o porquê.
wait_until() {
  local label="$1" check="$2" explain="${3:-}"
  local deadline=$((SECONDS + wait_seconds))
  until "${check}"; do
    if ((SECONDS >= deadline)); then
      [[ -n "${explain}" ]] && "${explain}"
      fail "${label}: não aconteceu em ${wait_seconds} s"
    fi
    sleep 1
  done
}

# Junta os itens de todas as páginas de uma lista, como um array JSON; falha se alguma página não responder 200.
all_items() {
  local url="$1" separator='?' cursor="" items='[]' page
  [[ "${url}" == *\?* ]] && separator='&'
  while true; do
    [[ "$(request GET "${url}${cursor:+${separator}cursor=${cursor}}")" == 200 ]] || return 1
    page="$(jq -c .items "${body}")"
    items="$(jq -cn --argjson items "${items}" --argjson page "${page}" '$items + $page')"
    cursor="$(jq -r '.nextCursor // empty | @uri' "${body}")"
    [[ -n "${cursor}" ]] || break
  done
  printf '%s\n' "${items}"
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke atividades" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Smoke atividades ${run_id}\"}" -H "Idempotency-Key: activities-${run_id}-access-workspace"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}" -H "Idempotency-Key: activities-${run_id}-access-member" -H 'If-Match: "0"'
ok "pessoa e workspace ${workspace_id} com o papel Administrador"

readonly workspace_path="${process_url}/v1/workspaces/${workspace_id}"
call 200 GET "${workspace_path}/activity-types"
jq -e '[.items[] | "\(.name).v\(.version)"] | index("http.request.v1") != null and index("email.send.v1") != null' \
  "${body}" >/dev/null || fail "o catálogo de atividades não tem http.request.v1 e email.send.v1: $(head -c 300 "${body}")"
ok "catálogo de atividades com http.request.v1 e email.send.v1"

send_json 201 POST "${workspace_path}/connections" "$(jq -cn --arg name "Floci ${run_id}" \
  --arg destination "${http_destination}" \
  '{name: $name, type: "http", destination: $destination, capacity: 2, ratePerMinute: 30}')" \
  -H "Idempotency-Key: activities-${run_id}-connection-http"
http_connection="$(jq -r .connectionId "${body}")"
[[ "$(jq -r .ratePerMinute "${body}")" == 30 ]] || fail "a conexão HTTP voltou com $(jq -c . "${body}")"
send_json 201 POST "${workspace_path}/connections" "$(jq -cn --arg name "Respostas ${run_id}" \
  --arg destination "${reply_to}" \
  '{name: $name, type: "email", destination: $destination, allowedRecipientDomains: ["example.com"]}')" \
  -H "Idempotency-Key: activities-${run_id}-connection-email"
email_connection="$(jq -r .connectionId "${body}")"
[[ "$(jq -c .allowedRecipientDomains "${body}")" == '["example.com"]' ]] ||
  fail "a conexão de e-mail voltou com $(jq -c . "${body}")"
ok "conexões ${http_connection} (http, ${http_destination}) e ${email_connection} (e-mail, resposta para ${reply_to})"

# WHY: o @json do jq escreve a string entre aspas, que é o literal de string da CEL.
document="$(jq -cn --arg http "${http_connection}" --arg email "${email_connection}" \
  --arg path "${http_path}" --arg to "${recipient}" --arg subject "${subject}" '
  {version: 2, lanes: [], graph: {nodes: [
    {id: "start", type: "start", position: {x: 40, y: 0}, data: {label: "Início", trigger: "manual"}},
    {id: "consultar", type: "automated-task", position: {x: 0, y: 120}, data: {label: "Consultar a saúde do Floci",
      key: "consultar", activityType: "http.request.v1", connectionId: $http, inputMappings: [
        {id: "m-method", key: "method", expression: ("GET" | @json)},
        {id: "m-path", key: "path", expression: ($path | @json)}]}},
    {id: "avisar", type: "send-message", position: {x: 0, y: 240}, data: {label: "Avisar por e-mail",
      key: "avisar", activityType: "email.send.v1", connectionId: $email, inputMappings: [
        {id: "m-to", key: "to", expression: ($to | @json)},
        {id: "m-subject", key: "subject", expression: ($subject | @json)},
        {id: "m-body", key: "body", expression: "etapas.consultar.body"}]}},
    {id: "end", type: "end", position: {x: 40, y: 360}, data: {label: "Fim", outcome: "completed"}}],
  edges: [
    {id: "start-consultar", source: "start", target: "consultar", sourceHandle: "out", targetHandle: "in"},
    {id: "consultar-avisar", source: "consultar", target: "avisar", sourceHandle: "out", targetHandle: "in"},
    {id: "avisar-end", source: "avisar", target: "end", sourceHandle: "out", targetHandle: "in"}]}}')"
readonly document
send_json 201 POST "${workspace_path}/processes" \
  "$(jq -cn --argjson document "${document}" '{name: "Smoke das atividades", document: $document}')" \
  -H "Idempotency-Key: activities-${run_id}-process"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${workspace_path}/processes/${process_id}/versions" -H "Idempotency-Key: activities-${run_id}-publish" \
  -H "If-Match: \"${revision}\""
[[ "$(jq -r .semantics "${body}")" == 6 ]] ||
  fail "a versão publicada nasceu com a semântica $(jq -r .semantics "${body}"), e não 6"
ok "versão 1 do processo ${process_id} publicada na semântica 6 (http.request.v1 e email.send.v1)"

readonly boards_url="${board_url}/v1/workspaces/${workspace_id}/boards"
readonly cards_url="${board_url}/v1/workspaces/${workspace_id}/cards"
command_json 201 POST "${boards_url}" board '{"name":"Quadro das atividades"}'
board_id="$(jq -r .id "${body}")"
readonly board_path="${boards_url}/${board_id}"
command_json 201 POST "${board_path}/columns" column-inbox '{"name":"Entrada"}'
inbox_column="$(jq -r .id "${body}")"
command_json 201 POST "${board_path}/columns" column-trigger '{"name":"Consultar"}'
trigger_column="$(jq -r .id "${body}")"
command_json 200 PUT "${board_path}/bindings/atividades" binding "$(jq -cn \
  --arg trigger "${trigger_column}" --arg process "${process_id}" \
  '{triggerColumnId: $trigger, processId: $process, processVersion: 1, milestones: [],
    onAutomatedMoveAtCapacity: "exceed"}')"
command_json 201 POST "${board_path}/cards" card "{\"columnId\":\"${inbox_column}\",\"title\":\"Pedido das atividades\"}"
card_id="$(jq -r .id "${body}")"
started_at="$(date +%s%3N)"
command_json 200 POST "${cards_url}/${card_id}/moves" move "{\"columnId\":\"${trigger_column}\"}"
run="$(jq -r .runId "${body}")"
[[ -n "${run}" && "${run}" != null ]] || fail "o movimento para a coluna de gatilho não reservou a execução"
ok "cartão movido para Consultar: execução ${run} reservada"

readonly runs_url="${run_url}/v1/workspaces/${workspace_id}/runs"

run_is_closed() {
  [[ "$(request GET "${runs_url}/${run}")" == 200 ]] || return 1
  [[ "$(jq -r .lifecycle "${body}")" == closed ]]
}

# Mostra a execução e os incidentes abertos dela, para a falha dizer onde parou.
explain_run() {
  request GET "${runs_url}/${run}" >/dev/null || true
  printf 'execução: %s\n' "$(jq -c '{lifecycle, activations, closing}' "${body}" 2>/dev/null | head -c 800)"
  request GET "${run_url}/v1/workspaces/${workspace_id}/incidents?state=open" >/dev/null || true
  printf 'incidentes abertos: %s\n' \
    "$(jq -c --arg run "${run}" '[.items[]? | select(.runId == $run) | {cause, detail}]' "${body}" 2>/dev/null)"
}

wait_until "a execução ${run} encerrar" run_is_closed explain_run
closed_at="$(date +%s%3N)"
[[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução encerrou com $(jq -c .closing "${body}")"
ok "execução encerrada (completed) em $((closed_at - started_at)) ms depois do movimento"
jq -e --arg marker "${health_marker}" \
  '.data.consultar.values.status == 200 and (.data.consultar.values.body | contains($marker))' "${body}" >/dev/null ||
  fail "o resultado da requisição HTTP nos dados da execução é $(jq -c '.data.consultar' "${body}" | head -c 400)"
ok "resultado HTTP nos dados da execução: status 200 e corpo com ${health_marker}"
message_id="$(jq -r '.data.avisar.values.messageId // empty' "${body}")"
[[ -n "${message_id}" ]] || fail "o envio do e-mail não deixou messageId nos dados: $(jq -c '.data.avisar' "${body}")"
ok "resultado do envio nos dados da execução: messageId ${message_id}"

timeline='[]'
http_summary=""

# WHY: a linha do tempo chega alguns segundos depois da projeção da execução
# (vem pela outbox), então a conferência espera os quatro fatos das atividades.
timeline_has_activity_facts() {
  local started completed
  timeline="$(all_items "${runs_url}/${run}/timeline")" || return 1
  started="$(jq '[.[] | select(.type == "run.activity-started.v1")] | length' <<<"${timeline}")"
  completed="$(jq '[.[] | select(.type == "run.activity-completed.v1")] | length' <<<"${timeline}")"
  http_summary="$(jq -r \
    '[.[] | select(.type == "run.activity-completed.v1" and .body.step == "consultar")][0].body.summary // empty' \
    <<<"${timeline}")"
  [[ "${started}" == 2 && "${completed}" == 2 && "${http_summary}" == "HTTP 200" ]]
}

explain_timeline() {
  printf 'linha do tempo: %s; resumo da requisição: %s\n' "$(jq -c 'map(.type)' <<<"${timeline}")" "${http_summary:-nenhum}"
}

wait_until "a linha do tempo ter 2 activity-started e 2 activity-completed" timeline_has_activity_facts explain_timeline
ok "linha do tempo: 2 activity-started e 2 activity-completed, o da requisição com o resumo ${http_summary}"

mapfile -t effect_keys < <(jq -r '.[] | select(.type == "run.activity-started.v1") | .body.effectKey' <<<"${timeline}")
for effect_key in "${effect_keys[@]}"; do
  effect="$(aws_local dynamodb get-item --table-name "${activity_table}" --consistent-read \
    --key "{\"PK\":{\"S\":\"EFFECT#${effect_key}\"},\"SK\":{\"S\":\"EFFECT\"}}")"
  [[ "$(jq -r '.Item.state.S // empty' <<<"${effect}")" == "done" ]] ||
    fail "o efeito ${effect_key} na tabela do activity-worker está $(jq -c '.Item.state // "ausente"' <<<"${effect}")"
done
ok "efeitos done na tabela do activity-worker: ${effect_keys[*]}"

ses_message=""

message_in_mailbox() {
  ses_message="$(curl -sS --max-time 10 "${endpoint}/_aws/ses" |
    jq -c --arg subject "${subject}" '[.messages[] | select(.Subject == $subject)][0] // empty')" || return 1
  [[ -n "${ses_message}" ]]
}

wait_until "a mensagem chegar à caixa do SES do Floci" message_in_mailbox
jq -e --arg sender "${sender}" --arg to "${recipient}" --arg reply "${reply_to}" --arg marker "${health_marker}" \
  '.Source == $sender and .Destination.ToAddresses == [$to] and .ReplyToAddresses == [$reply]
    and (.Body.text_part | contains($marker))' <<<"${ses_message}" >/dev/null ||
  fail "a mensagem na caixa do SES é $(jq -c '{Source, Destination, ReplyToAddresses, Subject}' <<<"${ses_message}")"
ok "mensagem $(jq -r .Id <<<"${ses_message}") na caixa do SES: de ${sender} para ${recipient}, Reply-To ${reply_to}, assunto '${subject}', corpo com a resposta HTTP"

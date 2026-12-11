#!/usr/bin/env bash
# Smoke do percurso da execução no Floci, com tudo implantado (README do run):
# publica uma versão com uma tarefa (com um campo de valor inicial calculado) e
# um marco no Fim, vincula ao quadro, move o cartão para a coluna de gatilho,
# espera a tarefa no task com o valor inicial, decide e confere o cartão na
# coluna do marco e a execução encerrada com os dados da tarefa, com o tempo de
# cada trecho. Na saída, apaga o que criou direto nas tabelas e no bucket.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${JOURNEY_WAIT_SECONDS:-90}"
run_id="$(date +%s).$$"
readonly run_id
readonly email="run-journey.${run_id}@example.com"
readonly password='Percurso-Senha-12345'
readonly milestone='Concluído'
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"review","type":"task","position":{"x":0,"y":120},"data":{"label":"Analisar pedido","fields":[
{"id":"f-total","label":"Total","type":"number","required":false,"key":"total","initial":"2.0 * 500.0"}]}},
{"id":"end","type":"end","position":{"x":40,"y":240},"data":{"label":"Fim","outcome":"completed","milestone":"Concluído"}}],"edges":[
{"id":"start-review","source":"start","target":"review","sourceHandle":"out","targetHandle":"in"},
{"id":"review-end","source":"review","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local parameter="$1"
  aws_local ssm get-parameter --name "/playground/local/${region}/${parameter}" --query Parameter.Value --output text
}

ok() { printf 'ok     %s\n' "$1"; }
fail() {
  printf 'FALHA  %s\n' "$1"
  exit 1
}

millis() {
  date +%s%3N
}

access_url="$(ssm_value access/api/base-url)"
process_url="$(ssm_value process/api/base-url)"
board_url="$(ssm_value board/api/base-url)"
task_url="$(ssm_value task/api/base-url)"
run_url="$(ssm_value run/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
access_table="$(ssm_value access/table/name)"
process_table="$(ssm_value process/table/name)"
board_table="$(ssm_value board/table/name)"
task_table="$(ssm_value task/table/name)"
run_table="$(ssm_value run/table/name)"
drafts_bucket="$(ssm_value process/drafts-bucket/name)"
readonly access_url process_url board_url task_url run_url pool_id
readonly access_table process_table board_table task_table run_table drafts_bucket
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

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    for table in "${process_table}" "${board_table}" "${task_table}" "${run_table}"; do
      delete_workspace_items "${table}" || true
    done
    delete_draft_versions || true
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
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# Faz o pedido, grava o corpo e imprime o status.
request() {
  local method="$1" url="$2"
  shift 2
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' \
    -H "Authorization: Bearer ${access_token}" "$@" "${url}"
}

# O pedido que precisa dar o status esperado; a prova para se não der.
call() {
  local expected="$1" method="$2" url="$3"
  shift 3
  local status
  status="$(request "${method}" "${url}" "$@")"
  [[ "${status}" == "${expected}" ]] || fail "${method} ${url}: esperado ${expected}, veio ${status}: $(head -c 300 "${body}")"
}

send_json() {
  local expected="$1" method="$2" url="$3" json="$4"
  shift 4
  call "${expected}" "${method}" "${url}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

# Toda escrita do board e do task exige a chave de idempotência.
command_json() {
  local expected="$1" method="$2" url="$3" key="$4" json="$5"
  send_json "${expected}" "${method}" "${url}" "${json}" -H "Idempotency-Key: journey-${run_id}-${key}"
}

# Repete a conferência (uma função) até ela passar ou o prazo acabar.
wait_until() {
  local label="$1" check="$2"
  local deadline=$((SECONDS + wait_seconds))
  until "${check}"; do
    ((SECONDS < deadline)) || fail "${label}: não aconteceu em ${wait_seconds} s"
    sleep 0.5
  done
}

readonly ws_path_suffix="/v1/workspaces"
task_id=""

task_is_open() {
  [[ "$(request GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks?boardId=${board_id}")" == 200 ]] || return 1
  task_id="$(jq -r --arg card "${card_id}" '.items[] | select(.cardId == $card and .state == "open") | .taskId' "${body}" | head -n 1)"
  [[ -n "${task_id}" ]]
}

card_in_milestone_column() {
  [[ "$(request GET "${board_url}${ws_path_suffix}/${workspace_id}/cards/${card_id}")" == 200 ]] || return 1
  [[ "$(jq -r .columnId "${body}")" == "${done_column}" && "$(jq -r .runId "${body}")" == null ]]
}

run_is_closed() {
  [[ "$(request GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run}")" == 200 ]] || return 1
  [[ "$(jq -r .lifecycle "${body}")" == closed ]]
}

# O estado de cada etapa que o run devolve para o diagrama, na ordem start, review, end.
step_states() {
  jq -r '[.stepStates.states.start, .stepStates.states.review, .stepStates.states.end]
    | map(. // "-") | join(",")' "${body}"
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Percurso run" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-code-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Percurso run ${run_id}\"}"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}"
ok "pessoa e workspace ${workspace_id} com o papel Administrador"

readonly processes_url="${process_url}${ws_path_suffix}/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${document}" '{name: "Percurso do run", document: $document}')"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: journey-${run_id}-publish" \
  -H "If-Match: \"${revision}\""
ok "versão 1 do processo ${process_id} publicada (tarefa Analisar pedido e marco ${milestone} no Fim)"

readonly boards_url="${board_url}${ws_path_suffix}/${workspace_id}/boards"
command_json 201 POST "${boards_url}" board '{"name":"Quadro do percurso"}'
board_id="$(jq -r .id "${body}")"
readonly board_path="${boards_url}/${board_id}"
command_json 201 POST "${board_path}/columns" column-inbox '{"name":"Entrada"}'
inbox_column="$(jq -r .id "${body}")"
command_json 201 POST "${board_path}/columns" column-trigger '{"name":"Triagem"}'
trigger_column="$(jq -r .id "${body}")"
command_json 201 POST "${board_path}/columns" column-done "{\"name\":\"${milestone}\"}"
done_column="$(jq -r .id "${body}")"
command_json 200 PUT "${board_path}/bindings/percurso" binding "$(jq -cn \
  --arg trigger "${trigger_column}" --arg process "${process_id}" --arg milestone "${milestone}" \
  --arg done "${done_column}" \
  '{triggerColumnId: $trigger, processId: $process, processVersion: 1,
    milestones: [{milestone: $milestone, columnId: $done}]}')"
ok "quadro ${board_id} vinculado: gatilho em Triagem, marco ${milestone} na coluna ${milestone}"

readonly cards_url="${board_url}${ws_path_suffix}/${workspace_id}/cards"
command_json 201 POST "${board_path}/cards" card "{\"columnId\":\"${inbox_column}\",\"title\":\"Pedido do percurso\"}"
card_id="$(jq -r .id "${body}")"

moved_at="$(millis)"
command_json 200 POST "${cards_url}/${card_id}/moves" move "{\"columnId\":\"${trigger_column}\"}"
run="$(jq -r .runId "${body}")"
[[ -n "${run}" && "${run}" != null ]] || fail "o movimento para a coluna de gatilho não reservou a execução"
ok "cartão movido para Triagem: execução ${run} reservada (startPending $(jq -r .startPending "${body}"))"

wait_until "a tarefa da execução aparecer no task" task_is_open
task_at="$(millis)"
ok "tarefa ${task_id} aberta no task em $((task_at - moved_at)) ms depois do movimento"
call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run}"
[[ "$(step_states)" == "done,active,-" ]] ||
  fail "o estado das etapas com a tarefa aberta é $(jq -c .stepStates "${body}")"
ok "estado das etapas com a tarefa aberta: início concluído, tarefa em curso ($(jq -c .stepStates.takenExits "${body}"))"
call 200 GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_id}"
[[ "$(jq -r '.initialValues["f-total"]' "${body}")" == 1000 ]] ||
  fail "os valores iniciais da tarefa são $(jq -c .initialValues "${body}")"
ok "tarefa com o valor inicial calculado pelo interpretador ($(jq -c .initialValues "${body}"))"

decided_at="$(millis)"
command_json 202 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_id}/decisions" decide \
  '{"action":"complete","values":{"f-total":1500},"note":"Conferido"}'
wait_until "o cartão chegar à coluna do marco, sem a reserva" card_in_milestone_column
card_at="$(millis)"
ok "cartão na coluna ${milestone}, reserva liberada, em $((card_at - decided_at)) ms depois da decisão"

wait_until "a execução encerrar" run_is_closed
closed_at="$(millis)"
cause="$(jq -r .closing.cause "${body}")"
outcome="$(jq -r .closing.outcome.kind "${body}")"
[[ "${cause}" == completed ]] || fail "a execução encerrou com ${cause}, e não completed"
ok "execução encerrada (${cause}, desfecho ${outcome}) em $((closed_at - decided_at)) ms depois da decisão"
[[ "$(step_states)" == "done,done,done" ]] ||
  fail "o estado das etapas da execução encerrada é $(jq -c .stepStates "${body}")"
ok "estado das etapas da execução encerrada: as três concluídas ($(jq -c .stepStates.takenExits "${body}"))"
jq -e '.data.review.values.total == 1500 and .data.review.note == "Conferido"' "${body}" >/dev/null ||
  fail "os dados do processo da execução encerrada são $(jq -c .data "${body}")"
ok "dados do processo da execução encerrada: a tarefa com o total e a observação ($(jq -c .data.review "${body}"))"
ok "percurso inteiro em $((closed_at - moved_at)) ms (movimento até o encerramento)"

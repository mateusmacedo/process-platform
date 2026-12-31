#!/usr/bin/env bash
# Smoke do percurso da execução no Floci, com tudo implantado (README do run):
# publica uma versão com uma tarefa (com um campo de valor inicial calculado),
# uma tarefa humana atribuída ao papel Aprovadores e um marco no Fim, vincula
# ao quadro, move o cartão para a coluna de gatilho, espera a tarefa no task com
# o valor inicial e a decide; depois, com duas pessoas de teste (A com o papel
# Aprovadores, B só com o papel Conferentes), confere que a aprovação está na
# caixa de A e não na de B, que B não pode assumi-la e que A a assume e decide;
# a coluna do marco tem limite rígido 1, ocupado por outro cartão, e o vínculo
# espera a vaga (ADR 0042): o cartão fica esperando, com a execução ativa, até
# o ocupante sair; por fim, o cartão na coluna do marco uma vez só e a execução
# encerrada com os dados da tarefa, com o tempo de cada trecho. Depois, no mesmo
# workspace e quadro, confere o controle da execução da semântica 2 (ADR 0043),
# um processo publicado por cenário: temporizador de 1 minuto sem tarefa; sinal
# pela rota, e repetido; pausa com um marco esperando o board e uma tarefa;
# tarefa vencida virando incidente, resolvido com `retry`; mãe e filha
# (listagem, saída lida, cancelamento); compensação. Os relógios de 1 minuto
# começam antes e são conferidos por último. Com JOURNEY_CAPACITY_WAIT_EXPIRES=1
# e o board-consumer implantado com CAPACITY_WAIT_TIMEOUT=PT1M, confere também a
# espera por vaga vencida: incidente no run e `retry` devolvendo o cartão à fila.
# Na saída, apaga o que criou: as três pessoas, os papéis e os membros, e o que
# ficou nas tabelas e no bucket.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${JOURNEY_WAIT_SECONDS:-90}"
run_id="$(date +%s).$$"
readonly run_id
readonly email="run-journey.${run_id}@example.com"
readonly approver_email="run-journey-a.${run_id}@example.com"
readonly outsider_email="run-journey-b.${run_id}@example.com"
readonly password='Percurso-Senha-12345'
readonly milestone='Concluído'
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly approvers_placeholder='@APPROVERS_ROLE@'
readonly document_template='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"review","type":"task","position":{"x":0,"y":120},"data":{"label":"Analisar pedido","fields":[
{"id":"f-total","label":"Total","type":"number","required":false,"key":"total","initial":"2.0 * 500.0"}]}},
{"id":"approve","type":"human-task","position":{"x":0,"y":200},"data":{"label":"Aprovar pedido","role":"Aprovadores",
"assignee":{"kind":"role","id":"@APPROVERS_ROLE@"}}},
{"id":"end","type":"end","position":{"x":40,"y":320},"data":{"label":"Fim","outcome":"completed","milestone":"Concluído"}}],"edges":[
{"id":"start-review","source":"start","target":"review","sourceHandle":"out","targetHandle":"in"},
{"id":"review-approve","source":"review","target":"approve","sourceHandle":"out","targetHandle":"in"},
{"id":"approve-end","source":"approve","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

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
approver_token=""
outsider_token=""
approver_id=""
outsider_id=""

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

# A pessoa no access: o perfil e o vínculo com o provedor; o membro sai com o workspace.
delete_person() {
  local id="$1"
  [[ -n "${id}" && "${id}" != null ]] || return 0
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}" || true
  aws_local dynamodb delete-item --table-name "${access_table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null || true
}

cleanup() {
  for user in "${email}" "${approver_email}" "${outsider_email}"; do
    aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${user}" >/dev/null 2>&1 || true
  done
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    for table in "${process_table}" "${board_table}" "${task_table}" "${run_table}"; do
      delete_workspace_items "${table}" || true
    done
    delete_draft_versions || true
    aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
      --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" |
      delete_items "${access_table}" || true
  fi
  for id in "${person_id}" "${approver_id}" "${outsider_id}"; do
    delete_person "${id}"
  done
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# Faz o pedido com o token dado, grava o corpo e imprime o status.
request_as() {
  local token="$1" method="$2" url="$3"
  shift 3
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' \
    -H "Authorization: Bearer ${token}" "$@" "${url}"
}

# O pedido de quem administra a plataforma e montou o percurso.
request() {
  request_as "${access_token}" "$@"
}

# O pedido que precisa dar o status esperado; a prova para se não der.
# WHY: o 5xx de estouro de tempo no Floci é transitório e o cliente certo repete o pedido; só se repete o que é seguro
# (leitura, ou escrita com a chave de idempotência, que devolve o mesmo resultado), uma vez, e o aviso fica no log.
call_as() {
  local token="$1" expected="$2" method="$3" url="$4"
  shift 4
  local status
  status="$(request_as "${token}" "${method}" "${url}" "$@")"
  if [[ "${status}" == 5?? ]] && [[ "${method}" == GET || "$*" == *Idempotency-Key* ]]; then
    printf 'aviso  %s %s respondeu %s (%s); repetido uma vez\n' "${method}" "${url}" "${status}" \
      "$(jq -rc '.error.code // "sem corpo"' "${body}" 2>/dev/null || echo 'sem corpo')"
    sleep 2
    status="$(request_as "${token}" "${method}" "${url}" "$@")"
  fi
  [[ "${status}" == "${expected}" ]] || fail "${method} ${url}: esperado ${expected}, veio ${status}: $(head -c 300 "${body}")"
}

call() {
  call_as "${access_token}" "$@"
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

# A escrita do task feita por outra pessoa, com o token dela.
command_as() {
  local token="$1" expected="$2" method="$3" url="$4" key="$5"
  shift 5
  call_as "${token}" "${expected}" "${method}" "${url}" -H "Idempotency-Key: journey-${run_id}-${key}" "$@"
}

# Cria a pessoa de teste no Cognito, sem administrar a plataforma, e imprime o token dela.
person_token() {
  local person_email="$1" name="$2"
  aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${person_email}" \
    --message-action SUPPRESS --user-attributes Name=email,Value="${person_email}" Name=email_verified,Value=true \
    Name=name,Value="${name}" >/dev/null
  aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${person_email}" \
    --password "${password}" --permanent
  bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${person_email}" "${password}" |
    jq -r .access_token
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

approval_id=""

approval_in_box_of_approver() {
  [[ "$(request_as "${approver_token}" GET "${task_url}${ws_path_suffix}/${workspace_id}/me/tasks?state=open")" == 200 ]] ||
    return 1
  approval_id="$(jq -r --arg card "${card_id}" '.items[] | select(.cardId == $card and .step == "approve") | .taskId' \
    "${body}" | head -n 1)"
  [[ -n "${approval_id}" ]]
}

card_waiting_for_slot() {
  [[ "$(request GET "${board_url}${ws_path_suffix}/${workspace_id}/cards/${card_id}")" == 200 ]] || return 1
  [[ "$(jq -r '.capacityWait.state // empty' "${body}")" == waiting ]] &&
    [[ "$(jq -r .columnId "${body}")" != "${done_column}" ]]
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
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Percurso run ${run_id}\"}" -H "Idempotency-Key: journey-${run_id}-access-workspace"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}" -H "Idempotency-Key: journey-${run_id}-access-member" -H 'If-Match: "0"'
ok "pessoa e workspace ${workspace_id} com o papel Administrador"

readonly task_permissions='["tasks:read","tasks:complete"]'
send_json 201 POST "${access_url}/workspaces/${workspace_id}/roles" \
  "{\"name\":\"Aprovadores\",\"permissions\":${task_permissions}}" -H "Idempotency-Key: journey-${run_id}-access-approvers-role"
approvers_role="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces/${workspace_id}/roles" \
  "{\"name\":\"Conferentes\",\"permissions\":${task_permissions}}" -H "Idempotency-Key: journey-${run_id}-access-checkers-role"
checkers_role="$(jq -r .id "${body}")"
approver_token="$(person_token "${approver_email}" "Percurso A")"
call_as "${approver_token}" 200 GET "${access_url}/me"
approver_id="$(jq -r .id "${body}")"
outsider_token="$(person_token "${outsider_email}" "Percurso B")"
call_as "${outsider_token}" 200 GET "${access_url}/me"
outsider_id="$(jq -r .id "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${approver_id}" \
  "{\"roles\":[\"${approvers_role}\"]}" -H "Idempotency-Key: journey-${run_id}-access-approver" -H 'If-Match: "0"'
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${outsider_id}" \
  "{\"roles\":[\"${checkers_role}\"]}" -H "Idempotency-Key: journey-${run_id}-access-outsider" -H 'If-Match: "0"'
ok "papéis Aprovadores e Conferentes (tasks:read e tasks:complete); A ${approver_id} com Aprovadores, B ${outsider_id} com Conferentes"

readonly document="${document_template/"${approvers_placeholder}"/${approvers_role}}"
readonly processes_url="${process_url}${ws_path_suffix}/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${document}" '{name: "Percurso do run", document: $document}')" \
  -H "Idempotency-Key: journey-${run_id}-process"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: journey-${run_id}-publish" \
  -H "If-Match: \"${revision}\""
ok "versão 1 do processo ${process_id} publicada (Analisar pedido, Aprovar pedido para Aprovadores e marco ${milestone} no Fim)"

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
command_json 201 POST "${board_path}/cards" card-occupant "{\"columnId\":\"${done_column}\",\"title\":\"Ocupante da vaga\"}"
occupant_id="$(jq -r .id "${body}")"
command_json 200 PUT "${board_path}/columns/${done_column}/wip-limit" wip-limit '{"limit":1,"strict":true}'
ok "coluna ${milestone} com limite rígido 1, ocupada pelo cartão ${occupant_id}"
command_json 200 PUT "${board_path}/bindings/percurso" binding "$(jq -cn \
  --arg trigger "${trigger_column}" --arg process "${process_id}" --arg milestone "${milestone}" \
  --arg done "${done_column}" \
  '{triggerColumnId: $trigger, processId: $process, processVersion: 1,
    milestones: [{milestone: $milestone, columnId: $done}], onAutomatedMoveAtCapacity: "wait"}')"
[[ "$(jq -r .onAutomatedMoveAtCapacity "${body}")" == wait ]] ||
  fail "o vínculo voltou com onAutomatedMoveAtCapacity $(jq -r .onAutomatedMoveAtCapacity "${body}")"
ok "quadro ${board_id} vinculado: gatilho em Triagem, marco ${milestone} na coluna ${milestone}, esperando vaga na coluna cheia"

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

command_json 202 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_id}/decisions" decide \
  '{"action":"complete","values":{"f-total":1500},"note":"Conferido"}'
ok "tarefa Analisar pedido decidida"

readonly my_tasks_url="${task_url}${ws_path_suffix}/${workspace_id}/me/tasks?state=open"
readonly approval_path_prefix="${task_url}${ws_path_suffix}/${workspace_id}/tasks"
wait_until "a tarefa Aprovar pedido chegar à caixa de A" approval_in_box_of_approver
ok "tarefa ${approval_id} na caixa de A, que tem o papel Aprovadores"
call_as "${outsider_token}" 200 GET "${my_tasks_url}"
[[ "$(jq -r --arg id "${approval_id}" '[.items[] | select(.taskId == $id)] | length' "${body}")" == 0 ]] ||
  fail "a tarefa do papel Aprovadores apareceu na caixa de B"
ok "a caixa de B, sem o papel Aprovadores, não tem a tarefa"
command_as "${outsider_token}" 403 POST "${approval_path_prefix}/${approval_id}/claims" claim-outsider
[[ "$(jq -r .error.code "${body}")" == not_eligible ]] || fail "B assumir a tarefa recusou com $(jq -c .error "${body}")"
ok "B não pode assumir a tarefa (403 not_eligible)"
command_as "${approver_token}" 200 POST "${approval_path_prefix}/${approval_id}/claims" claim-approver
[[ "$(jq -r .claim.personId "${body}")" == "${approver_id}" ]] ||
  fail "a tarefa assumida por A ficou com $(jq -c .claim "${body}")"
ok "A assume a tarefa"

decided_at="$(millis)"
command_as "${approver_token}" 202 POST "${approval_path_prefix}/${approval_id}/decisions" decide-approval \
  -H 'Content-Type: application/json' --data '{"action":"complete"}'
ok "A decide a tarefa Aprovar pedido"
wait_until "o cartão esperar vaga na coluna cheia do marco" card_waiting_for_slot
waiting_at="$(millis)"
call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run}"
[[ "$(jq -r .lifecycle "${body}")" == active ]] ||
  fail "a execução com o cartão esperando vaga está $(jq -r .lifecycle "${body}")"
ok "cartão esperando vaga na coluna ${milestone} e execução ainda ativa, em $((waiting_at - decided_at)) ms depois da decisão de A"

command_json 200 POST "${cards_url}/${occupant_id}/moves" move-occupant "{\"columnId\":\"${inbox_column}\"}"
released_at="$(millis)"
ok "o cartão ${occupant_id} sai da coluna ${milestone} e abre a vaga"
wait_until "o cartão chegar à coluna do marco, sem a reserva" card_in_milestone_column
card_at="$(millis)"
ok "cartão na coluna ${milestone}, reserva liberada, em $((card_at - released_at)) ms depois da vaga aberta"
call 200 GET "${cards_url}/${card_id}/activity"
[[ "$(jq --arg done "${done_column}" \
  '[.items[] | select(.type == "card.moved.v1" and .body.toColumnId == $done)] | length' "${body}")" == 1 ]] ||
  fail "o cartão não entrou na coluna ${milestone} uma vez só: $(jq -c '[.items[].type]' "${body}")"
[[ "$(jq '[.items[] | select(.type == "card.milestone-applied.v1" and .body.result == "applied")] | length' \
  "${body}")" == 1 ]] || fail "o marco não foi respondido uma vez só: $(jq -c '[.items[].type]' "${body}")"
ok "o cartão entrou na coluna ${milestone} uma vez, com uma resposta applied ao marco"

wait_until "a execução encerrar" run_is_closed
closed_at="$(millis)"
cause="$(jq -r .closing.cause "${body}")"
outcome="$(jq -r .closing.outcome.kind "${body}")"
[[ "${cause}" == completed ]] || fail "a execução encerrou com ${cause}, e não completed"
ok "execução encerrada (${cause}, desfecho ${outcome}) em $((closed_at - released_at)) ms depois da vaga aberta"
[[ "$(step_states)" == "done,done,done" ]] ||
  fail "o estado das etapas da execução encerrada é $(jq -c .stepStates "${body}")"
ok "estado das etapas da execução encerrada: as três concluídas ($(jq -c .stepStates.takenExits "${body}"))"
jq -e '.data.review.values.total == 1500 and .data.review.note == "Conferido"' "${body}" >/dev/null ||
  fail "os dados do processo da execução encerrada são $(jq -c .data "${body}")"
ok "dados do processo da execução encerrada: a tarefa com o total e a observação ($(jq -c .data.review "${body}"))"
ok "percurso inteiro em $((closed_at - moved_at)) ms (movimento até o encerramento)"

readonly runs_url="${run_url}${ws_path_suffix}/${workspace_id}/runs"
readonly tasks_url="${task_url}${ws_path_suffix}/${workspace_id}/tasks"
readonly incidents_url="${run_url}${ws_path_suffix}/${workspace_id}/incidents"
readonly signal_event='pagamento-confirmado'
readonly held_milestone='Retido'
readonly document_head='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},'
readonly document_end='{"id":"end","type":"end","position":{"x":40,"y":480},"data":{"label":"Fim","outcome":"completed"}}'
readonly timer_nodes='{"id":"wait","type":"timer","position":{"x":0,"y":120},"data":{"label":"Aguardar a janela",
"timerMode":"duration","duration":{"amount":1,"unit":"minutes"}}},
{"id":"after","type":"task","position":{"x":0,"y":240},"data":{"label":"Depois do temporizador"}},'
readonly timer_edges='"edges":[
{"id":"start-wait","source":"start","target":"wait","sourceHandle":"out","targetHandle":"in"},
{"id":"wait-after","source":"wait","target":"after","sourceHandle":"out","targetHandle":"in"},
{"id":"after-end","source":"after","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly signal_nodes='{"id":"payment","type":"wait-event","position":{"x":0,"y":120},"data":{"label":"Aguardar o pagamento",
"eventName":"pagamento-confirmado"}},
{"id":"after","type":"task","position":{"x":0,"y":240},"data":{"label":"Depois do sinal"}},'
readonly signal_edges='"edges":[
{"id":"start-payment","source":"start","target":"payment","sourceHandle":"out","targetHandle":"in"},
{"id":"payment-after","source":"payment","target":"after","sourceHandle":"received","targetHandle":"in"},
{"id":"after-end","source":"after","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly pause_nodes='{"id":"split","type":"parallel-split","position":{"x":40,"y":100},"data":{"label":"Em paralelo",
"branches":[{"id":"marked","label":"Marco"},{"id":"plain","label":"Tarefa"}]}},
{"id":"before-marker","type":"task","position":{"x":0,"y":220},"data":{"label":"Antes do marco"}},
{"id":"marked-step","type":"task","position":{"x":0,"y":300},"data":{"label":"Ramo do marco","milestone":"Retido"}},
{"id":"plain-step","type":"task","position":{"x":200,"y":220},"data":{"label":"Ramo da tarefa"}},
{"id":"join","type":"parallel-join","position":{"x":40,"y":340},"data":{"label":"Juntar","pairId":"split"}},'
readonly pause_edges='"edges":[
{"id":"start-split","source":"start","target":"split","sourceHandle":"out","targetHandle":"in"},
{"id":"split-marked","source":"split","target":"before-marker","sourceHandle":"marked","targetHandle":"in"},
{"id":"before-marked","source":"before-marker","target":"marked-step","sourceHandle":"out","targetHandle":"in"},
{"id":"split-plain","source":"split","target":"plain-step","sourceHandle":"plain","targetHandle":"in"},
{"id":"marked-join","source":"marked-step","target":"join","sourceHandle":"out","targetHandle":"in"},
{"id":"plain-join","source":"plain-step","target":"join","sourceHandle":"out","targetHandle":"in"},
{"id":"join-end","source":"join","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly expiry_nodes='{"id":"approve-expiring","type":"human-task","position":{"x":0,"y":120},"data":{"label":"Aprovar com prazo",
"role":"Aprovadores","assignee":{"kind":"role","id":"@APPROVERS_ROLE@"},"dueIn":{"amount":1,"unit":"minutes"},
"onExpiry":"open-incident"}},'
readonly expiry_edges='"edges":[
{"id":"start-approve","source":"start","target":"approve-expiring","sourceHandle":"out","targetHandle":"in"},
{"id":"approve-end","source":"approve-expiring","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly child_nodes='{"id":"child-pay","type":"task","position":{"x":0,"y":120},"data":{"label":"Cobrar","key":"pagar",
"fields":[{"id":"f-valor","label":"Valor","type":"number","required":false,"key":"valor"}]}},'
readonly child_edges='"edges":[
{"id":"start-pay","source":"start","target":"child-pay","sourceHandle":"out","targetHandle":"in"},
{"id":"pay-end","source":"child-pay","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly mother_nodes='{"id":"call","type":"subprocess","position":{"x":0,"y":120},"data":{"label":"Chamar a cobrança",
"dataOutputs":[{"id":"o1","key":"total","expression":"etapas.pagar.valor"}]}},
{"id":"after","type":"task","position":{"x":0,"y":260},"data":{"label":"Fechar o pedido"}},'
readonly mother_edges='"edges":[
{"id":"start-call","source":"start","target":"call","sourceHandle":"out","targetHandle":"in"},
{"id":"call-after","source":"call","target":"after","sourceHandle":"out","targetHandle":"in"},
{"id":"after-end","source":"after","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly compensation_nodes='{"id":"reserve","type":"human-task","position":{"x":0,"y":120},"data":{"label":"Reservar",
"role":"Aprovadores","assignee":{"kind":"role","id":"@APPROVERS_ROLE@"},"compensation":"Cancelar a reserva",
"compensationAssignee":{"kind":"role","id":"@APPROVERS_ROLE@"}}},
{"id":"hold","type":"task","position":{"x":0,"y":260},"data":{"label":"Aguardar a entrega"}},'
readonly compensation_edges='"edges":[
{"id":"start-reserve","source":"start","target":"reserve","sourceHandle":"out","targetHandle":"in"},
{"id":"reserve-hold","source":"reserve","target":"hold","sourceHandle":"out","targetHandle":"in"},
{"id":"hold-end","source":"hold","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

# O documento do cenário: o início e o fim comuns, os nós do cenário e as ligações, com o papel Aprovadores no lugar.
scenario_document() {
  local nodes="$1" edges="$2"
  local assembled="${document_head}
${nodes}
${document_end}],${edges}"
  printf '%s' "${assembled//@APPROVERS_ROLE@/${approvers_role}}"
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

# O id da tarefa da etapa na execução, no estado dado (ou em qualquer, com `any`); vazio quando não há.
task_of() {
  local run_ref="$1" step="$2" state="$3" items
  items="$(all_items "${tasks_url}?boardId=${board_id}")" || return 1
  jq -r --arg run "${run_ref}" --arg step "${step}" --arg state "${state}" \
    '[.[] | select(.runId == $run and .step == $step and ($state == "any" or .state == $state))][0].taskId // empty' \
    <<<"${items}"
}

# Quantas tarefas a execução teve na etapa, em qualquer estado.
task_count() {
  local run_ref="$1" step="$2" items
  items="$(all_items "${tasks_url}?boardId=${board_id}")" || return 1
  jq --arg run "${run_ref}" --arg step "${step}" '[.[] | select(.runId == $run and .step == $step)] | length' <<<"${items}"
}

# Quantas tarefas a execução teve, de qualquer etapa e em qualquer estado.
task_count_of_run() {
  local run_ref="$1" items
  items="$(all_items "${tasks_url}?boardId=${board_id}")" || return 1
  jq --arg run "${run_ref}" '[.[] | select(.runId == $run)] | length' <<<"${items}"
}

# Quantos fatos do tipo (e, quando dado, com o texto no corpo) a linha do tempo da execução tem.
count_facts() {
  local run_ref="$1" type="$2" text="${3:-}" items
  items="$(all_items "${runs_url}/${run_ref}/timeline")" || return 1
  jq --arg type "${type}" --arg text "${text}" \
    '[.[] | select(.type == $type and ($text == "" or (.body | tostring | contains($text))))] | length' <<<"${items}"
}

# WHY: a linha do tempo chega alguns segundos depois da projeção da execução (vem pela outbox), então a contagem
# espera o valor esperado; contagem a mais não se desfaz, e falha na hora.
expect_facts() {
  local run_ref="$1" type="$2" expected="$3" text="${4:-}" actual seen
  local deadline=$((SECONDS + wait_seconds))
  while true; do
    actual="$(count_facts "${run_ref}" "${type}" "${text}")" || actual="sem resposta"
    [[ "${actual}" == "${expected}" ]] && return 0
    [[ "${actual}" =~ ^[0-9]+$ ]] && ((actual > expected)) && break
    ((SECONDS < deadline)) || break
    sleep 1
  done
  seen="$(all_items "${runs_url}/${run_ref}/timeline" | jq -r 'map(.type) | join(" ")')" || seen="sem resposta"
  fail "a linha do tempo de ${run_ref} tem ${actual} fato(s) ${type}${text:+ com ${text}}, e eram ${expected}; ela tem: ${seen}"
}

# A tarefa como ela está agora, no corpo da última resposta.
read_task() {
  local task_ref="$1"
  call 200 GET "${tasks_url}/${task_ref}"
}

# Cria o processo com o documento, publica a versão 1 (semântica 2) e deixa o id em published_process_id.
published_process_id=""
publish_process() {
  local name="$1" graph_document="$2" key="$3" revision
  send_json 201 POST "${processes_url}" \
    "$(jq -cn --arg name "${name}" --argjson document "${graph_document}" '{name: $name, document: $document}')" \
    -H "Idempotency-Key: journey-${run_id}-process-${key}"
  published_process_id="$(jq -r .id "${body}")"
  revision="$(jq -r .draftRevision.id "${body}")"
  call 201 POST "${processes_url}/${published_process_id}/versions" -H "Idempotency-Key: journey-${run_id}-publish-${key}" \
    -H "If-Match: \"${revision}\""
  [[ "$(jq -r .semantics "${body}")" == 6 ]] ||
    fail "a versão publicada de ${key} nasceu com a semântica $(jq -r .semantics "${body}"), e não 6"
}

# Cria uma coluna de gatilho no quadro e vincula a versão 1 do processo a ela; deixa a coluna em trigger_column_id.
trigger_column_id=""
bind_process() {
  local key="$1" process="$2" milestones="$3" capacity="$4"
  command_json 201 POST "${board_path}/columns" "column-${key}" "{\"name\":\"Gatilho ${key}\"}"
  trigger_column_id="$(jq -r .id "${body}")"
  command_json 200 PUT "${board_path}/bindings/${key}" "binding-${key}" "$(jq -cn \
    --arg trigger "${trigger_column_id}" --arg process "${process}" --argjson milestones "${milestones}" \
    --arg capacity "${capacity}" \
    '{triggerColumnId: $trigger, processId: $process, processVersion: 1, milestones: $milestones,
      onAutomatedMoveAtCapacity: $capacity}')"
}

# Cria um cartão na coluna de entrada e o move para a coluna de gatilho; deixa o cartão e a execução reservada.
started_card=""
started_run=""
start_run_on() {
  local key="$1" trigger="$2" title="$3"
  command_json 201 POST "${board_path}/cards" "card-${key}" "{\"columnId\":\"${inbox_column}\",\"title\":\"${title}\"}"
  started_card="$(jq -r .id "${body}")"
  command_json 200 POST "${cards_url}/${started_card}/moves" "move-${key}" "{\"columnId\":\"${trigger}\"}"
  started_run="$(jq -r .runId "${body}")"
  [[ -n "${started_run}" && "${started_run}" != null ]] ||
    fail "o movimento para a coluna de gatilho de ${key} não reservou a execução"
}

watched_run=""
watched_waiting=""
found_activation=""
found_child=""

# A execução vigiada tem uma ativação esperando pelo que watched_waiting diz.
watched_run_waits() {
  [[ "$(request GET "${runs_url}/${watched_run}")" == 200 ]] || return 1
  found_activation="$(jq -r --arg waiting "${watched_waiting}" \
    '[.activations[] | select(.waiting == $waiting)][0].activationId // empty' "${body}")"
  found_child="$(jq -r --arg waiting "${watched_waiting}" \
    '[.activations[] | select(.waiting == $waiting)][0].childRunId // empty' "${body}")"
  [[ -n "${found_activation}" ]]
}

wait_for_waiting() {
  watched_run="$1"
  watched_waiting="$2"
  wait_until "a execução ${watched_run} esperar em ${watched_waiting}" watched_run_waits
}

watched_lifecycle=""
watched_pending=""

# A execução vigiada está no ciclo de vida dado e, quando watched_pending não é vazio, com esse pedido pendente.
watched_run_in_state() {
  [[ "$(request GET "${runs_url}/${watched_run}")" == 200 ]] || return 1
  [[ "$(jq -r .lifecycle "${body}")" == "${watched_lifecycle}" ]] || return 1
  [[ -z "${watched_pending}" || "$(jq -r '.pending.kind // "none"' "${body}")" == "${watched_pending}" ]]
}

wait_for_state() {
  watched_run="$1"
  watched_lifecycle="$2"
  watched_pending="${3:-}"
  wait_until "a execução ${watched_run} ficar ${watched_lifecycle}${watched_pending:+ com ${watched_pending}}" \
    watched_run_in_state
}

watched_step=""
watched_task_state=""
found_task=""

watched_task_exists() {
  found_task="$(task_of "${watched_run}" "${watched_step}" "${watched_task_state}")" || return 1
  [[ -n "${found_task}" ]]
}

wait_for_task() {
  watched_run="$1"
  watched_step="$2"
  watched_task_state="$3"
  wait_until "a tarefa ${watched_step} da execução ${watched_run} ficar ${watched_task_state}" watched_task_exists
}

watched_card=""
watched_column=""

# O cartão vigiado espera vaga e ainda não entrou na coluna do marco.
watched_card_waits() {
  [[ "$(request GET "${cards_url}/${watched_card}")" == 200 ]] || return 1
  [[ "$(jq -r '.capacityWait.state // empty' "${body}")" == waiting ]] &&
    [[ "$(jq -r .columnId "${body}")" != "${watched_column}" ]]
}

watched_incident_run=""
found_incident=""

# O incidente aberto da execução vigiada, com o id em found_incident.
watched_incident_open() {
  local items
  items="$(all_items "${incidents_url}?state=open")" || return 1
  found_incident="$(jq -r --arg run "${watched_incident_run}" '[.[] | select(.runId == $run)][0].incidentId // empty' \
    <<<"${items}")"
  [[ -n "${found_incident}" ]]
}

# Quantas vezes o incidente da execução aparece na lista dos abertos do workspace (o id é `incident-<n>` por execução).
open_incident_count() {
  local run_ref="$1" incident="$2" items
  items="$(all_items "${incidents_url}?state=open")" || return 1
  jq --arg run "${run_ref}" --arg incident "${incident}" \
    '[.[] | select(.runId == $run and .incidentId == $incident)] | length' <<<"${items}"
}

# A tarefa da etapa que o administrador decide, sem valores.
complete_as_admin() {
  local task="$1" key="$2"
  command_json 202 POST "${tasks_url}/${task}/decisions" "decide-${key}" '{"action":"complete"}'
}

# A tarefa atribuída ao papel Aprovadores: A a assume e a conclui.
complete_as_approver() {
  local task="$1" key="$2"
  command_as "${approver_token}" 200 POST "${tasks_url}/${task}/claims" "claim-${key}"
  command_as "${approver_token}" 202 POST "${tasks_url}/${task}/decisions" "decide-${key}" \
    -H 'Content-Type: application/json' --data '{"action":"complete"}'
}

# Um pedido de controle da execução (pausa, retomada, cancelamento, sinal, resolução) com a chave de idempotência.
send_control() {
  local expected="$1" run_ref="$2" route="$3" key="$4" json="$5"
  send_json "${expected}" POST "${runs_url}/${run_ref}/${route}" "${json}" -H "Idempotency-Key: journey-${run_id}-${key}"
}

send_signal() {
  local expected="$1" run_ref="$2" activation="$3" event="$4" key="$5"
  send_control "${expected}" "${run_ref}" signals "${key}" \
    "$(jq -cn --arg activation "${activation}" --arg event "${event}" '{activationId: $activation, eventName: $event}')"
}

expect_error_code() {
  local expected_code="$1" refusal="$2"
  [[ "$(jq -r .error.code "${body}")" == "${expected_code}" ]] ||
    fail "${refusal}: a recusa veio com $(jq -c .error "${body}"), e devia ser ${expected_code}"
}

timer_run=""
timer_started_at=0
expiry_run=""
expiry_started_at=0

# O temporizador de 1 minuto abre sem tarefa, com o vencimento na ativação; o fim dele é conferido por último.
start_timer_scenario() {
  local due_at due_in_seconds
  publish_process "Percurso temporizador ${run_id}" "$(scenario_document "${timer_nodes}" "${timer_edges}")" timer
  bind_process timer "${published_process_id}" '[]' exceed
  start_run_on timer "${trigger_column_id}" "Pedido com temporizador"
  timer_run="${started_run}"
  timer_started_at="$(millis)"
  wait_for_waiting "${timer_run}" time
  due_at="$(jq -r '.activations[] | select(.waiting == "time") | .dueAt' "${body}")"
  due_in_seconds=$(($(date -d "${due_at}" +%s) - $(date +%s)))
  ((due_in_seconds > 0 && due_in_seconds <= 65)) ||
    fail "o temporizador de 1 minuto vence em ${due_in_seconds} s (${due_at})"
  [[ "$(jq -r '.activations[] | select(.waiting == "time") | .taskId' "${body}")" == null ]] ||
    fail "a ativação do temporizador tem tarefa: $(jq -c .activations "${body}")"
  [[ "$(task_count_of_run "${timer_run}")" == 0 ]] || fail "o temporizador abriu tarefa para uma pessoa"
  expect_facts "${timer_run}" run.timer-started.v1 1
  ok "temporizador de 1 minuto aberto sem tarefa na execução ${timer_run}, vence em ${due_in_seconds} s (${due_at})"
}

finish_timer_scenario() {
  local elapsed
  wait_for_task "${timer_run}" after open
  elapsed=$(($(millis) - timer_started_at))
  ((elapsed >= 55000)) || fail "o temporizador de 1 minuto venceu em ${elapsed} ms"
  [[ "$(task_count "${timer_run}" wait)" == 0 ]] || fail "o temporizador teve tarefa para uma pessoa"
  expect_facts "${timer_run}" run.timer-withdrawn.v1 0
  ok "o temporizador venceu sozinho em ${elapsed} ms e a etapa seguinte abriu (tarefa ${found_task}), sem tarefa para o temporizador"
  complete_as_admin "${found_task}" timer-after
  wait_for_state "${timer_run}" closed
  [[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução do temporizador encerrou com $(jq -c .closing "${body}")"
  ok "execução do temporizador encerrada (completed)"
}

# A espera por evento recebe o sinal pela rota; as recusas e a repetição do mesmo sinal.
check_signal_scenario() {
  local run_ref activation receipt
  publish_process "Percurso sinal ${run_id}" "$(scenario_document "${signal_nodes}" "${signal_edges}")" signal
  bind_process signal "${published_process_id}" '[]' exceed
  start_run_on signal "${trigger_column_id}" "Pedido com sinal"
  run_ref="${started_run}"
  wait_for_waiting "${run_ref}" signal
  activation="${found_activation}"
  [[ "$(jq -r '.activations[] | select(.waiting == "signal") | .eventName' "${body}")" == "${signal_event}" ]] ||
    fail "a espera por evento aguarda $(jq -c .activations "${body}")"
  [[ "$(task_count_of_run "${run_ref}")" == 0 ]] || fail "a espera por evento abriu tarefa para uma pessoa"
  expect_facts "${run_ref}" run.signal-wait-started.v1 1
  ok "espera pelo evento ${signal_event} aberta sem tarefa (ativação ${activation})"

  send_signal 409 "${run_ref}" activation-que-nao-existe "${signal_event}" signal-unknown-activation
  expect_error_code activation_not_waiting "o sinal para a ativação que não existe"
  send_signal 409 "${run_ref}" "${activation}" outro-evento signal-other-event
  expect_error_code activation_not_waiting "o sinal com outro evento"
  ok "o sinal para ativação inexistente e o de outro evento são recusados (409 activation_not_waiting)"

  send_signal 202 "${run_ref}" "${activation}" "${signal_event}" signal-first
  receipt="$(jq -cS . "${body}")"
  [[ "$(jq -r .activationId "${body}")" == "${activation}" && "$(jq -r .eventName "${body}")" == "${signal_event}" ]] ||
    fail "o recibo do sinal veio com ${receipt}"
  send_signal 202 "${run_ref}" "${activation}" "${signal_event}" signal-first
  [[ "$(jq -cS . "${body}")" == "${receipt}" ]] || fail "o mesmo sinal repetido devolveu outro recibo: $(jq -c . "${body}"), e era ${receipt}"
  ok "o sinal é aceito (202) e repetido com a mesma chave devolve o mesmo recibo ${receipt}"

  wait_for_task "${run_ref}" after open
  send_signal 202 "${run_ref}" "${activation}" "${signal_event}" signal-first
  [[ "$(jq -cS . "${body}")" == "${receipt}" ]] || fail "o sinal repetido depois da entrega devolveu outro recibo"
  send_signal 409 "${run_ref}" "${activation}" "${signal_event}" signal-late
  expect_error_code activation_not_waiting "o sinal depois da entrega"
  expect_facts "${run_ref}" run.signal-requested.v1 1
  expect_facts "${run_ref}" run.step-decided.v1 1 received
  ok "a etapa seguinte abriu (tarefa ${found_task}), o sinal foi entregue uma vez só e o sinal tardio é recusado"
  complete_as_admin "${found_task}" signal-after
  wait_for_state "${run_ref}" closed
  ok "execução do sinal encerrada ($(jq -r .closing.cause "${body}"))"
}

# Pausa com dois ramos em curso: "pausa solicitada" até o marco ser respondido, pausada só depois, retomada soltando o retido.
check_pause_scenario() {
  local held_column occupant run_ref card_ref plain_task marked_task
  command_json 201 POST "${board_path}/columns" column-held "{\"name\":\"${held_milestone}\"}"
  held_column="$(jq -r .id "${body}")"
  command_json 201 POST "${board_path}/cards" card-held-occupant \
    "{\"columnId\":\"${held_column}\",\"title\":\"Ocupante da coluna ${held_milestone}\"}"
  occupant="$(jq -r .id "${body}")"
  command_json 200 PUT "${board_path}/columns/${held_column}/wip-limit" wip-limit-held '{"limit":1,"strict":true}'
  publish_process "Percurso pausa ${run_id}" "$(scenario_document "${pause_nodes}" "${pause_edges}")" pause
  bind_process pause "${published_process_id}" \
    "$(jq -cn --arg milestone "${held_milestone}" --arg column "${held_column}" '[{milestone: $milestone, columnId: $column}]')" wait
  start_run_on pause "${trigger_column_id}" "Pedido com pausa"
  run_ref="${started_run}"
  card_ref="${started_card}"
  wait_for_task "${run_ref}" plain-step open
  plain_task="${found_task}"
  wait_for_task "${run_ref}" before-marker open
  complete_as_admin "${found_task}" pause-before-marker
  watched_card="${card_ref}"
  watched_column="${held_column}"
  wait_until "o marco do ramo esperar vaga na coluna ${held_milestone}" watched_card_waits
  ok "dois ramos em curso: a tarefa ${plain_task} aberta e o marco ${held_milestone} esperando vaga no board"

  send_control 202 "${run_ref}" pauses pause-request '{"reason":"Conferência do smoke"}'
  wait_for_state "${run_ref}" active pause
  sleep 5
  call 200 GET "${runs_url}/${run_ref}"
  [[ "$(jq -r .lifecycle "${body}")" == active && "$(jq -r '.pending.kind // "none"' "${body}")" == pause ]] ||
    fail "com o marco esperando, a pausa saiu de pausa solicitada: $(jq -c '{lifecycle, pending}' "${body}")"
  expect_facts "${run_ref}" run.paused.v1 0
  send_control 409 "${run_ref}" resumptions resume-too-early '{}'
  expect_error_code run_not_paused "retomar com a pausa só solicitada"
  ok "pausa solicitada (active com pending pause) enquanto o marco espera a vaga; retomar nesse estado é recusado (409 run_not_paused)"

  command_json 200 POST "${cards_url}/${occupant}/moves" move-held-occupant "{\"columnId\":\"${inbox_column}\"}"
  wait_for_state "${run_ref}" paused none
  expect_facts "${run_ref}" run.paused.v1 1
  call 200 GET "${cards_url}/${card_ref}"
  [[ "$(jq -r .columnId "${body}")" == "${held_column}" ]] || fail "o cartão não entrou na coluna ${held_milestone} antes de pausar"
  [[ "$(task_count "${run_ref}" marked-step)" == 0 ]] || fail "o ramo do marco abriu tarefa com a execução pausada"
  wait_for_task "${run_ref}" plain-step blocked
  command_json 409 POST "${tasks_url}/${plain_task}/decisions" decide-while-paused '{"action":"complete"}'
  expect_error_code run_paused "decidir a tarefa com a execução pausada"
  ok "pausada só depois da resposta do marco (cartão na coluna ${held_milestone}); a tarefa do outro ramo não aceita decisão (409 run_paused) e o que o marco abriria ficou retido"

  send_control 202 "${run_ref}" resumptions resume-request '{}'
  wait_for_state "${run_ref}" active none
  wait_for_task "${run_ref}" marked-step open
  marked_task="${found_task}"
  wait_for_task "${run_ref}" plain-step open
  ok "retomada: a tarefa ${marked_task}, que ficou retida, abriu, e a ${plain_task} voltou a aceitar decisão"
  complete_as_admin "${marked_task}" pause-marked
  complete_as_admin "${plain_task}" pause-plain
  wait_for_state "${run_ref}" closed
  [[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução da pausa encerrou com $(jq -c .closing "${body}")"
  ok "execução da pausa encerrada (completed) com os dois ramos concluídos"
}

# A tarefa vencida com `onExpiry` `open-incident` vira incidente; o `retry` reabre a etapa com tarefa nova.
start_expiry_scenario() {
  publish_process "Percurso vencimento ${run_id}" "$(scenario_document "${expiry_nodes}" "${expiry_edges}")" expiry
  bind_process expiry "${published_process_id}" '[]' exceed
  start_run_on expiry "${trigger_column_id}" "Pedido com prazo"
  expiry_run="${started_run}"
  wait_for_task "${expiry_run}" approve-expiring open
  expiry_started_at="$(millis)"
  ok "tarefa ${found_task} com prazo de 1 minuto e política open-incident aberta na execução ${expiry_run}"
}

# WHY: o vencimento chega ao task por outra mensagem (task.withdrawn.v1), sem
# ordem com o incidente do run; a tarefa fica expired pouco depois de ele abrir.
expiry_task_expired() {
  expired_task="$(task_of "${expiry_run}" approve-expiring expired)"
  [[ -n "${expired_task}" ]]
}

finish_expiry_scenario() {
  local elapsed incident new_task
  watched_incident_run="${expiry_run}"
  wait_until "o incidente da tarefa vencida abrir" watched_incident_open
  incident="${found_incident}"
  elapsed=$(($(millis) - expiry_started_at))
  ((elapsed >= 55000)) || fail "a tarefa de 1 minuto venceu em ${elapsed} ms"
  wait_until "a tarefa vencida ficar expired no task" expiry_task_expired
  call 200 GET "${incidents_url}?state=open"
  jq -e --arg run "${expiry_run}" --arg incident "${incident}" '.items[] | select(.runId == $run and .incidentId == $incident)
      | .cause == "task-expired" and .step == "approve-expiring" and .state == "open"
        and (.allowedResolutions | index("retry") != null)' "${body}" >/dev/null ||
    fail "o incidente aberto é $(jq -c --arg run "${expiry_run}" --arg incident "${incident}" \
      '.items[] | select(.runId == $run and .incidentId == $incident)' "${body}")"
  call 200 GET "${runs_url}/${expiry_run}"
  jq -e --arg incident "${incident}" '.activations[] | select(.waiting == "incident" and .incidentId == $incident)' \
    "${body}" >/dev/null || fail "a execução não mostra a ativação do incidente: $(jq -c .activations "${body}")"
  ok "incidente ${incident} (task-expired) aberto em ${elapsed} ms, com a tarefa ${expired_task} vencida e a resolução retry permitida"

  send_control 202 "${expiry_run}" "incidents/${incident}/resolutions" resolve-retry '{"kind":"retry"}'
  [[ "$(jq -r .incidentId "${body}")" == "${incident}" && "$(jq -r .kind "${body}")" == retry ]] ||
    fail "o recibo da resolução veio com $(jq -c . "${body}")"
  send_control 409 "${expiry_run}" "incidents/${incident}/resolutions" resolve-retry-again '{"kind":"retry"}'
  expect_error_code incident_resolved "a segunda resolução do incidente"
  ok "resolução retry aceita (202); outra resolução do mesmo incidente é recusada (409 incident_resolved)"

  wait_for_task "${expiry_run}" approve-expiring open
  new_task="${found_task}"
  [[ "${new_task}" != "${expired_task}" ]] || fail "o retry não abriu tarefa nova"
  [[ "$(open_incident_count "${expiry_run}" "${incident}")" == 0 ]] || fail "o incidente resolvido continua na lista dos abertos"
  expect_facts "${expiry_run}" run.incident-opened.v1 1
  expect_facts "${expiry_run}" run.incident-resolution-requested.v1 1
  ok "retry: a etapa reabriu com a tarefa nova ${new_task} e o incidente saiu da lista dos abertos"
  complete_as_approver "${new_task}" expiry-new
  wait_for_state "${expiry_run}" closed
  [[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução do vencimento encerrou com $(jq -c .closing "${body}")"
  ok "execução do vencimento encerrada (completed) com a tarefa reaberta"
}

mother_process_id=""
mother_trigger_column=""

# O processo da filha e o da mãe, que chama a versão 1 da filha e lê a saída dela; deixa o vínculo da mãe pronto.
publish_mother_and_child() {
  local child_document child_name child_id
  child_name="Percurso filha ${run_id}"
  child_document="$(scenario_document "${child_nodes}" "${child_edges}")"
  publish_process "${child_name}" "${child_document}" child
  child_id="${published_process_id}"
  publish_process "Percurso mãe ${run_id}" "$(scenario_document "${mother_nodes}" "${mother_edges}" |
    jq -c --arg process "${child_id}" --arg name "${child_name}" --argjson copy "$(jq -c .graph <<<"${child_document}")" \
      '(.graph.nodes[] | select(.id == "call") | .data) += {called: {definitionId: $process, name: $name, version: 1}, process: $copy}')" mother
  mother_process_id="${published_process_id}"
  bind_process mother "${mother_process_id}" '[]' exceed
  mother_trigger_column="${trigger_column_id}"
}

# Deixa a execução mãe esperando a filha e confere a filha: id, ligação com a mãe, cartão herdado e a lista `children`.
expect_child_of() {
  local run_ref="$1" card_ref="$2" activation child_run
  wait_for_waiting "${run_ref}" child
  activation="${found_activation}"
  child_run="${found_child}"
  [[ "${child_run}" == "${run_ref}.${activation}" ]] || fail "a filha tem o id ${child_run}, e devia ser ${run_ref}.${activation}"
  call 200 GET "${runs_url}/${run_ref}/children"
  jq -e --arg child "${child_run}" --arg run "${run_ref}" --arg activation "${activation}" \
    '(.items | length) == 1 and .items[0].runId == $child and .items[0].parentRunId == $run
      and .items[0].parentActivationId == $activation and .items[0].lifecycle == "active"' "${body}" >/dev/null ||
    fail "a lista de filhas da execução ${run_ref} é $(jq -c '.items | map({runId, parentRunId, parentActivationId, lifecycle})' "${body}")"
  call 200 GET "${runs_url}/${child_run}"
  [[ "$(jq -r .parentRunId "${body}")" == "${run_ref}" && "$(jq -r .cardId "${body}")" == "${card_ref}" ]] ||
    fail "a filha não herdou a mãe e o cartão: $(jq -c '{parentRunId, cardId}' "${body}")"
  found_child="${child_run}"
  wait_for_task "${child_run}" child-pay open
  ok "a execução ${run_ref} espera a filha ${child_run}, listada em children, com o cartão herdado e a tarefa ${found_task} aberta"
}

# A mãe lê a saída da filha e a mãe cancelada fecha a filha junto (cancelPropagation padrão: cancel).
check_child_scenarios() {
  local run_ref card_ref child_run child_task mother_output
  publish_mother_and_child

  start_run_on mother-output "${mother_trigger_column}" "Pedido com filha"
  run_ref="${started_run}"
  card_ref="${started_card}"
  expect_child_of "${run_ref}" "${card_ref}"
  child_run="${found_child}"
  child_task="${found_task}"
  command_json 202 POST "${tasks_url}/${child_task}/decisions" decide-child-pay '{"action":"complete","values":{"f-valor":1500}}'
  wait_for_task "${run_ref}" after open
  call 200 GET "${runs_url}/${child_run}"
  [[ "$(jq -r .lifecycle "${body}")" == closed && "$(jq -r .closing.cause "${body}")" == completed ]] ||
    fail "a filha concluída está $(jq -c '{lifecycle, closing}' "${body}")"
  complete_as_admin "${found_task}" mother-after
  wait_for_state "${run_ref}" closed
  jq -e '.data.call.values.total == 1500' "${body}" >/dev/null ||
    fail "a mãe não leu a saída da filha: $(jq -c .data "${body}")"
  mother_output="$(jq -c .data.call "${body}")"
  expect_facts "${run_ref}" run.child-started.v1 1
  expect_facts "${run_ref}" run.child-closed.v1 1 completed
  ok "a filha concluiu e a mãe leu a saída dela (${mother_output}); mãe encerrada (completed)"

  start_run_on mother-cancel "${mother_trigger_column}" "Pedido com filha cancelada"
  run_ref="${started_run}"
  card_ref="${started_card}"
  expect_child_of "${run_ref}" "${card_ref}"
  child_run="${found_child}"
  send_control 202 "${run_ref}" cancellations cancel-mother '{"reason":"Cancelamento do smoke"}'
  wait_for_state "${run_ref}" closed
  [[ "$(jq -r .closing.cause "${body}")" == cancelled ]] || fail "a mãe cancelada encerrou com $(jq -c .closing "${body}")"
  call 200 GET "${runs_url}/${child_run}"
  [[ "$(jq -r .lifecycle "${body}")" == closed && "$(jq -r .closing.cause "${body}")" == cancelled ]] ||
    fail "com a mãe encerrada, a filha está $(jq -c '{lifecycle, closing}' "${body}")"
  ok "a mãe cancelada (cancelPropagation cancel) só encerrou depois de a filha ${child_run} fechar cancelada"
}

# O cancelamento abre a tarefa de compensação da etapa concluída, na própria execução, que fica em cancelamento até ela ser feita.
check_compensation_scenario() {
  local run_ref reserve_task compensation_task
  publish_process "Percurso compensação ${run_id}" "$(scenario_document "${compensation_nodes}" "${compensation_edges}")" compensation
  bind_process compensation "${published_process_id}" '[]' exceed
  start_run_on compensation "${trigger_column_id}" "Pedido com compensação"
  run_ref="${started_run}"
  wait_for_task "${run_ref}" reserve open
  reserve_task="${found_task}"
  complete_as_approver "${reserve_task}" compensation-reserve
  wait_for_task "${run_ref}" hold open
  ok "etapa Reservar concluída e a execução ${run_ref} segue em Aguardar a entrega"

  send_control 202 "${run_ref}" cancellations cancel-compensating '{"reason":"Cancelamento com compensação"}'
  wait_for_task "${run_ref}" reserve open
  compensation_task="${found_task}"
  [[ "${compensation_task}" != "${reserve_task}" ]] || fail "o cancelamento não abriu tarefa de compensação"
  read_task "${compensation_task}"
  jq -e --arg run "${run_ref}" '.nodeKind == "compensation" and .stepName == "Desfazer: Reservar"
      and .description == "Cancelar a reserva" and .taskId == ($run + ".compensation-1")' "${body}" >/dev/null ||
    fail "a tarefa de compensação é $(jq -c '{taskId, nodeKind, step, stepName, description, state}' "${body}")"
  call 200 GET "${runs_url}/${run_ref}"
  [[ "$(jq -r .lifecycle "${body}")" == cancelling ]] ||
    fail "com a compensação aberta, a execução está $(jq -r .lifecycle "${body}"), e devia estar cancelling"
  jq -e '.activations[] | select(.activationId == "compensation-1")
      | .waiting == "person" and .compensationOf == "reserve" and .step == "reserve"' "${body}" >/dev/null ||
    fail "a ativação da compensação é $(jq -c .activations "${body}")"
  expect_facts "${run_ref}" run.compensation-started.v1 1
  ok "cancelamento: tarefa de compensação ${compensation_task} aberta (Desfazer: Reservar) e a execução em cancelling"

  complete_as_approver "${compensation_task}" compensation-undo
  wait_for_state "${run_ref}" closed
  [[ "$(jq -r .closing.cause "${body}")" == cancelled ]] || fail "a execução compensada encerrou com $(jq -c .closing "${body}")"
  expect_facts "${run_ref}" run.compensation-completed.v1 1
  ok "compensação feita e execução encerrada (cancelled)"
}

readonly capacity_milestone='Esperado'
readonly capacity_nodes='{"id":"capacity-step","type":"task","position":{"x":0,"y":120},"data":{"label":"Etapa com marco",
"milestone":"Esperado"}},'
readonly capacity_edges='"edges":[
{"id":"start-capacity","source":"start","target":"capacity-step","sourceHandle":"out","targetHandle":"in"},
{"id":"capacity-end","source":"capacity-step","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

capacity_run=""
capacity_card=""
capacity_column=""
capacity_occupant=""

# A espera por vaga vencida (o prazo de 1 minuto vem do CAPACITY_WAIT_TIMEOUT do board-consumer) abre incidente no run.
start_capacity_expiry_scenario() {
  command_json 201 POST "${board_path}/columns" column-capacity-milestone "{\"name\":\"${capacity_milestone}\"}"
  capacity_column="$(jq -r .id "${body}")"
  command_json 201 POST "${board_path}/cards" card-capacity-occupant \
    "{\"columnId\":\"${capacity_column}\",\"title\":\"Ocupante da coluna ${capacity_milestone}\"}"
  capacity_occupant="$(jq -r .id "${body}")"
  command_json 200 PUT "${board_path}/columns/${capacity_column}/wip-limit" wip-limit-capacity '{"limit":1,"strict":true}'
  publish_process "Percurso espera vencida ${run_id}" "$(scenario_document "${capacity_nodes}" "${capacity_edges}")" capacity
  bind_process capacity "${published_process_id}" \
    "$(jq -cn --arg milestone "${capacity_milestone}" --arg column "${capacity_column}" '[{milestone: $milestone, columnId: $column}]')" wait
  start_run_on capacity "${trigger_column_id}" "Pedido com espera vencida"
  capacity_run="${started_run}"
  capacity_card="${started_card}"
  watched_card="${capacity_card}"
  watched_column="${capacity_column}"
  wait_until "o marco esperar vaga na coluna ${capacity_milestone}" watched_card_waits
  ok "marco ${capacity_milestone} esperando vaga na execução ${capacity_run}, com o prazo de 1 minuto"
}

# O prazo vence, o run abre o incidente do marco; o `retry` recoloca o cartão na fila e, com a vaga aberta, o marco é aplicado.
finish_capacity_expiry_scenario() {
  local incident task
  watched_incident_run="${capacity_run}"
  wait_until "o incidente da espera por vaga vencida abrir" watched_incident_open
  incident="${found_incident}"
  call 200 GET "${incidents_url}?state=open"
  jq -e --arg run "${capacity_run}" --arg incident "${incident}" --arg milestone "${capacity_milestone}" \
    '.items[] | select(.runId == $run and .incidentId == $incident)
      | .cause == "capacity-expired" and .milestone == $milestone and .state == "open"
        and (.allowedResolutions | index("retry") != null and index("skip") != null and index("confirm") == null)' \
    "${body}" >/dev/null ||
    fail "o incidente da espera vencida é $(jq -c --arg run "${capacity_run}" --arg incident "${incident}" \
      '.items[] | select(.runId == $run and .incidentId == $incident)' "${body}")"
  call 200 GET "${cards_url}/${capacity_card}"
  [[ "$(jq -r '.capacityWait.state' "${body}")" == expired ]] ||
    fail "o cartão da espera vencida tem $(jq -c .capacityWait "${body}")"
  ok "espera vencida: incidente ${incident} (capacity-expired) aberto no run, com retry e skip permitidos, e o cartão com a espera expired"

  send_control 202 "${capacity_run}" "incidents/${incident}/resolutions" resolve-capacity-retry '{"kind":"retry"}'
  wait_until "o cartão voltar à fila da coluna ${capacity_milestone}" watched_card_waits
  [[ "$(open_incident_count "${capacity_run}" "${incident}")" == 0 ]] || fail "o incidente resolvido continua na lista dos abertos"
  ok "retry: o marco foi pedido de novo e o cartão voltou à fila (espera waiting, prazo novo)"

  command_json 200 POST "${cards_url}/${capacity_occupant}/moves" move-capacity-occupant "{\"columnId\":\"${inbox_column}\"}"
  wait_for_task "${capacity_run}" capacity-step open
  task="${found_task}"
  call 200 GET "${cards_url}/${capacity_card}"
  [[ "$(jq -r .columnId "${body}")" == "${capacity_column}" ]] ||
    fail "com a vaga aberta, o cartão ficou na coluna $(jq -r .columnId "${body}")"
  ok "a vaga abriu, o marco foi aplicado (cartão na coluna ${capacity_milestone}) e a etapa abriu (tarefa ${task})"
  complete_as_admin "${task}" capacity-step
  wait_for_state "${capacity_run}" closed
  [[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução da espera vencida encerrou com $(jq -c .closing "${body}")"
  expect_facts "${capacity_run}" run.incident-opened.v1 1
  ok "execução da espera vencida encerrada (completed)"
}

# WHY: o prazo da espera por vaga é de 24 h (CAPACITY_WAIT_TIMEOUT do board-consumer), então o cenário da espera vencida
# só roda com JOURNEY_CAPACITY_WAIT_EXPIRES=1, com o board-consumer implantado com CAPACITY_WAIT_TIMEOUT=PT1M.
capacity_expiry_enabled() {
  [[ "${JOURNEY_CAPACITY_WAIT_EXPIRES:-0}" == 1 ]]
}

start_timer_scenario
start_expiry_scenario
if capacity_expiry_enabled; then start_capacity_expiry_scenario; fi
check_signal_scenario
check_pause_scenario
check_child_scenarios
check_compensation_scenario
finish_timer_scenario
finish_expiry_scenario
if capacity_expiry_enabled; then finish_capacity_expiry_scenario; fi
ok "controle da execução conferido: temporizador, sinal, pausa, incidente, mãe e filha, compensação"

#!/usr/bin/env bash
# Smoke da migração de execuções entre versões no Floci (ADR 0049): a execução 1 é
# migrada da v1 para a v2 em lote; a execução 2, parada num nó que o plano não mapeia,
# fica não migrável. Confere o encerramento da antiga, a nova na v2, o cartão, as
# tarefas e o término. Na saída, apaga o que criou (como o smoke-journey.sh).
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${MIGRATION_WAIT_SECONDS:-90}"
run_id="$(date +%s).$$"
readonly run_id
readonly email="run-migration.${run_id}@example.com"
readonly approver_email="run-migration-a.${run_id}@example.com"
readonly outsider_email="run-migration-b.${run_id}@example.com"
readonly password='Migracao-Senha-12345'
readonly milestone='Concluído'
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly ws_path_suffix="/v1/workspaces"
readonly steps_started_at="$(date +%s)"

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

# WHY: cada gravação de revisão deixa um objeto no bucket versionado; só apagar cada versão e cada marcador o esvazia.
delete_draft_versions() {
  aws_local s3api list-object-versions --bucket "${drafts_bucket}" --prefix "${workspace_id}/" |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws_local s3api delete-object --bucket "${drafts_bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

delete_person() {
  local id="$1"
  [[ -n "${id}" && "${id}" != null ]] || return 0
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}" || true
  aws_local dynamodb delete-item --table-name "${access_table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null || true
}

# NOTE: com KEEP_ON_FAILURE=1, uma falha deixa o que o roteiro criou, para quem investiga ler o estado.
cleanup() {
  local status=$?
  if [[ "${status}" -ne 0 && "${KEEP_ON_FAILURE:-0}" == 1 ]]; then
    printf 'mantido para investigação: workspace=%s plano=%s\n' "${workspace_id:-}" "${plan_id:-}"
    return
  fi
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

request() {
  request_as "${access_token}" "$@"
}

# WHY: o 5xx de estouro de tempo no Floci é transitório; só se repete leitura ou escrita com Idempotency-Key, uma vez.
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

command_json() {
  local expected="$1" method="$2" url="$3" key="$4" json="$5"
  send_json "${expected}" "${method}" "${url}" "${json}" -H "Idempotency-Key: migration-${run_id}-${key}"
}

command_as() {
  local token="$1" expected="$2" method="$3" url="$4" key="$5"
  shift 5
  call_as "${token}" "${expected}" "${method}" "${url}" -H "Idempotency-Key: migration-${run_id}-${key}" "$@"
}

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

wait_until() {
  local label="$1"
  shift
  local deadline=$((SECONDS + wait_seconds))
  until "$@"; do
    ((SECONDS < deadline)) || fail "${label}: não aconteceu em ${wait_seconds} s"
    sleep 0.5
  done
}

# Tarefa aberta do cartão no quadro, em open_task (vazio se não houver).
open_task=""
open_task_of() {
  local card="$1"
  [[ "$(request GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks?boardId=${board_id}")" == 200 ]] || return 1
  open_task="$(jq -r --arg card "${card}" '[.items[] | select(.cardId == $card and .state == "open")][0].taskId // empty' "${body}")"
  [[ -n "${open_task}" ]]
}

# Aprovação do cartão na caixa de A (approver_token), em approval_task.
approval_task=""
approval_in_box_of() {
  local card="$1"
  [[ "$(request_as "${approver_token}" GET "${task_url}${ws_path_suffix}/${workspace_id}/me/tasks?state=open")" == 200 ]] ||
    return 1
  approval_task="$(jq -r --arg card "${card}" '[.items[] | select(.cardId == $card and .step == "approve")][0].taskId // empty' \
    "${body}")"
  [[ -n "${approval_task}" ]]
}

card_in_milestone_column() {
  local card="$1"
  [[ "$(request GET "${board_url}${ws_path_suffix}/${workspace_id}/cards/${card}")" == 200 ]] || return 1
  [[ "$(jq -r .columnId "${body}")" == "${done_column}" ]]
}

run_is_closed() {
  local run="$1"
  [[ "$(request GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run}")" == 200 ]] || return 1
  [[ "$(jq -r .lifecycle "${body}")" == closed ]]
}

run_waits_on_step() {
  local run="$1" step="$2"
  [[ "$(request GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run}")" == 200 ]] || return 1
  jq -e --arg step "${step}" '[.activations[] | select(.step == $step)] | length == 1' "${body}" >/dev/null
}

# Lê o campo com o mesmo caminho do run; falha com a lista de campos se o caminho não existir.
run_field() {
  local jq_path="$1"
  jq -r "${jq_path}" "${body}"
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Migração run" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Migração run ${run_id}\"}" -H "Idempotency-Key: migration-${run_id}-access-workspace"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}" -H "Idempotency-Key: migration-${run_id}-access-member" -H 'If-Match: "0"'
ok "pessoa e workspace ${workspace_id} com o papel Administrador"

readonly task_permissions='["tasks:read","tasks:complete"]'
send_json 201 POST "${access_url}/workspaces/${workspace_id}/roles" \
  "{\"name\":\"Aprovadores\",\"permissions\":${task_permissions}}" -H "Idempotency-Key: migration-${run_id}-access-approvers-role"
approvers_role="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces/${workspace_id}/roles" \
  "{\"name\":\"Conferentes\",\"permissions\":${task_permissions}}" -H "Idempotency-Key: migration-${run_id}-access-checkers-role"
checkers_role="$(jq -r .id "${body}")"
approver_token="$(person_token "${approver_email}" "Migração A")"
call_as "${approver_token}" 200 GET "${access_url}/me"
approver_id="$(jq -r .id "${body}")"
outsider_token="$(person_token "${outsider_email}" "Migração B")"
call_as "${outsider_token}" 200 GET "${access_url}/me"
outsider_id="$(jq -r .id "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${approver_id}" \
  "{\"roles\":[\"${approvers_role}\"]}" -H "Idempotency-Key: migration-${run_id}-access-approver" -H 'If-Match: "0"'
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${outsider_id}" \
  "{\"roles\":[\"${checkers_role}\"]}" -H "Idempotency-Key: migration-${run_id}-access-outsider" -H 'If-Match: "0"'
ok "papéis Aprovadores e Conferentes; A ${approver_id} com Aprovadores"

readonly document_v1='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"review","type":"task","position":{"x":0,"y":120},"data":{"label":"Analisar pedido","fields":[
{"id":"f-total","label":"Total","type":"number","required":false,"key":"total","initial":"2.0 * 500.0"}]}},
{"id":"approve","type":"human-task","position":{"x":0,"y":200},"data":{"label":"Aprovar pedido","role":"Aprovadores",
"assignee":{"kind":"role","id":"APPROVERS_ROLE"}}},
{"id":"end","type":"end","position":{"x":40,"y":320},"data":{"label":"Fim","outcome":"completed","milestone":"Concluído"}}],"edges":[
{"id":"start-review","source":"start","target":"review","sourceHandle":"out","targetHandle":"in"},
{"id":"review-approve","source":"review","target":"approve","sourceHandle":"out","targetHandle":"in"},
{"id":"approve-end","source":"approve","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly document_v1_final="${document_v1/APPROVERS_ROLE/${approvers_role}}"

readonly processes_url="${process_url}${ws_path_suffix}/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${document_v1_final}" '{name: "Migração do run", document: $document}')"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: migration-${run_id}-publish-v1" \
  -H "If-Match: \"${revision}\""
[[ "$(jq -r .number "${body}")" == 1 ]] || fail "a primeira publicação não é a versão 1: $(jq -c . "${body}")"
ok "versão 1 do processo ${process_id} publicada"

readonly boards_url="${board_url}${ws_path_suffix}/${workspace_id}/boards"
command_json 201 POST "${boards_url}" board '{"name":"Quadro da migração"}'
board_id="$(jq -r .id "${body}")"
readonly board_path="${boards_url}/${board_id}"
readonly cards_url="${board_url}${ws_path_suffix}/${workspace_id}/cards"
command_json 201 POST "${board_path}/columns" column-inbox '{"name":"Entrada"}'
inbox_column="$(jq -r .id "${body}")"
command_json 201 POST "${board_path}/columns" column-trigger '{"name":"Triagem"}'
trigger_column="$(jq -r .id "${body}")"
command_json 201 POST "${board_path}/columns" column-done "{\"name\":\"${milestone}\"}"
done_column="$(jq -r .id "${body}")"
command_json 200 PUT "${board_path}/bindings/migracao" binding "$(jq -cn \
  --arg trigger "${trigger_column}" --arg process "${process_id}" --arg milestone "${milestone}" \
  --arg done "${done_column}" \
  '{triggerColumnId: $trigger, processId: $process, processVersion: 1,
    milestones: [{milestone: $milestone, columnId: $done}], onAutomatedMoveAtCapacity: "wait"}')"
ok "quadro ${board_id} vinculado à versão 1 (gatilho em Triagem, marco ${milestone})"

command_json 201 POST "${board_path}/cards" card-one "{\"columnId\":\"${inbox_column}\",\"title\":\"Pedido 1\"}"
card_one="$(jq -r .id "${body}")"
command_json 200 POST "${cards_url}/${card_one}/moves" move-one "{\"columnId\":\"${trigger_column}\"}"
run_one="$(jq -r .runId "${body}")"
[[ -n "${run_one}" && "${run_one}" != null ]] || fail "o movimento do cartão 1 não reservou a execução"
wait_until "a tarefa Analisar pedido da execução 1 abrir" open_task_of "${card_one}"
task_one="${open_task}"
ok "execução 1 ${run_one} parada em Analisar pedido (tarefa ${task_one})"

command_json 201 POST "${board_path}/cards" card-two "{\"columnId\":\"${inbox_column}\",\"title\":\"Pedido 2\"}"
card_two="$(jq -r .id "${body}")"
command_json 200 POST "${cards_url}/${card_two}/moves" move-two "{\"columnId\":\"${trigger_column}\"}"
run_two="$(jq -r .runId "${body}")"
wait_until "a tarefa Analisar pedido da execução 2 abrir" open_task_of "${card_two}"
command_json 202 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${open_task}/decisions" decide-two \
  '{"action":"complete","values":{"f-total":900},"note":"Conferido"}'
wait_until "a aprovação da execução 2 chegar à caixa de A" approval_in_box_of "${card_two}"
ok "execução 2 ${run_two} parada em Aprovar pedido (aprovação ${approval_task})"

call 200 GET "${processes_url}/${process_id}"
draft_revision="$(jq -r .draftRevision.id "${body}")"
readonly document_v2='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"review","type":"task","position":{"x":0,"y":120},"data":{"label":"Analisar pedido (revisado)","fields":[
{"id":"f-total","label":"Total","type":"number","required":false,"key":"total","initial":"2.0 * 500.0"},
{"id":"f-note","label":"Observação","type":"text","required":false,"key":"note"}]}},
{"id":"approve","type":"human-task","position":{"x":0,"y":200},"data":{"label":"Aprovar pedido (v2)","role":"Aprovadores",
"assignee":{"kind":"role","id":"APPROVERS_ROLE"}}},
{"id":"end","type":"end","position":{"x":40,"y":320},"data":{"label":"Fim","outcome":"completed","milestone":"Concluído"}}],"edges":[
{"id":"start-review","source":"start","target":"review","sourceHandle":"out","targetHandle":"in"},
{"id":"review-approve","source":"review","target":"approve","sourceHandle":"out","targetHandle":"in"},
{"id":"approve-end","source":"approve","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly document_v2_final="${document_v2/APPROVERS_ROLE/${approvers_role}}"
send_json 200 PUT "${processes_url}/${process_id}/draft" \
  "$(jq -cn --argjson document "${document_v2_final}" '{document: $document}')" \
  -H "If-Match: \"${draft_revision}\""
call 200 GET "${processes_url}/${process_id}"
draft_revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: migration-${run_id}-publish-v2" \
  -H "If-Match: \"${draft_revision}\""
[[ "$(jq -r .number "${body}")" == 2 ]] || fail "a segunda publicação não é a versão 2: $(jq -c . "${body}")"
ok "versão 2 do processo ${process_id} publicada (mesma tarefa, com campo opcional f-note)"

# NOTE: com SEED_ONLY=1 o roteiro só prepara o cenário (duas execuções paradas e a versão 2 publicada) e o deixa para a
# conferência pela tela; sai com código 3 para a limpeza guardar o estado, como em KEEP_ON_FAILURE.
if [[ "${SEED_ONLY:-0}" == 1 ]]; then
  KEEP_ON_FAILURE=1
  printf 'PREPARADO email=%s senha=%s workspace=%s processo=%s quadro=%s execucao1=%s execucao2=%s\n' \
    "${email}" "${password}" "${workspace_id}" "${process_id}" "${board_id}" "${run_one}" "${run_two}"
  exit 3
fi

readonly migration_plans_url="${run_url}${ws_path_suffix}/${workspace_id}/migration-plans"
send_json 201 POST "${migration_plans_url}" \
  "$(jq -cn --arg process "${process_id}" '{processId: $process, fromVersion: 1, toVersion: 2,
    nodeMap: {start: "start", review: "review", end: "end"}}')" \
  -H "Idempotency-Key: migration-${run_id}-plan"
plan_id="$(jq -r .id "${body}")"
ok "plano ${plan_id} da versão 1 para a 2 (o nó Aprovar pedido fica sem mapeamento)"

call 202 POST "${migration_plans_url}/${plan_id}/analyses" -H "Idempotency-Key: migration-${run_id}-analysis"
analysis_id="$(jq -r .id "${body}")"
readonly analysis_url="${migration_plans_url}/${plan_id}/analyses/${analysis_id}"
# WHY: a análise marca DONE antes de gravar as entradas (DynamoMigrationAnalyses.save grava o cabeçalho primeiro); a leitura espera as duas entradas que o roteiro criou, com tempo limite.
analysis_done() {
  [[ "$(request GET "${analysis_url}")" == 200 ]] || return 1
  [[ "$(jq -r .status "${body}")" == DONE ]] && [[ "$(jq ".entries | length" "${body}")" == 2 ]]
}
wait_until "a análise ${analysis_id} terminar com as duas execuções" analysis_done
jq -e --arg run "${run_one}" '[.entries[] | select(.runId == $run and .verdict == "migratable")] | length == 1' \
  "${body}" >/dev/null || fail "a execução 1 não está migrável na análise: $(jq -c .entries "${body}")"
jq -e --arg run "${run_two}" '[.entries[] | select(.runId == $run and .verdict == "not_migratable"
  and (.reasons | index("node_unmapped")))] | length == 1' "${body}" >/dev/null ||
  fail "a execução 2 não está não migrável por nó não mapeado: $(jq -c .entries "${body}")"
ok "análise: execução 1 migrável no review; execução 2 não migrável (node_unmapped) no approve"

wait_until "a tarefa Analisar pedido da execução 1 continuar aberta" open_task_of "${card_one}"
task_before="${open_task}"
call 200 GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_before}"
candidates_before="$(jq -c '.candidates' "${body}")"
due_before="$(jq -r '.dueAt' "${body}")"
ok "tarefa antes da migração: ${task_before} (candidatos ${candidates_before}, prazo ${due_before})"

readonly batches_url="${run_url}${ws_path_suffix}/${workspace_id}/migration-plans/${plan_id}/batches"
batch_body="$(jq -cn --arg analysis "${analysis_id}" --arg run "${run_one}" '{analysisId: $analysis, runIds: [$run]}')"
send_json 202 POST "${batches_url}" "${batch_body}" -H "Idempotency-Key: migration-${run_id}-batch"
batch_id="$(jq -r .id "${body}")"
cp "${body}" "${work_dir}/batch-first.json"
batch_started_at="${SECONDS}"
readonly batch_url="${run_url}${ws_path_suffix}/${workspace_id}/migration-batches/${batch_id}"
batch_done() {
  [[ "$(request GET "${batch_url}")" == 200 ]] || return 1
  [[ "$(jq -r '.report.done // 0' "${body}")" == 1 ]] || [[ "$(jq -r '.report.failed // 0' "${body}")" != 0 ]]
}
for _ in $(seq 1 "${wait_seconds}"); do batch_done && break; sleep 1; done
batch_done || fail "o lote ${batch_id} não migrou a execução 1: $(jq -c . "${body}" | head -c 1500)"
[[ "$(jq -r '.report.done' "${body}")" == 1 ]] || fail "o lote terminou com $(jq -c '.report,.items' "${body}")"
ok "lote ${batch_id} com a execução 1 migrada em $((SECONDS - batch_started_at)) s: $(jq -c '.report' "${body}")"

call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run_one}"
[[ "$(jq -r .lifecycle "${body}")" == closed && "$(jq -r .closing.cause "${body}")" == migrated ]] ||
  fail "a execução antiga não encerrou como migrated: $(jq -c '{lifecycle, closing}' "${body}")"
run_new="$(jq -r .migratedTo "${body}")"
[[ -n "${run_new}" && "${run_new}" != null ]] || fail "a execução antiga não tem migratedTo"
ok "execução antiga ${run_one} encerrada como migrated, migratedTo ${run_new}"

call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run_new}"
[[ "$(jq -r .lifecycle "${body}")" == active && "$(jq -r .migratedFrom "${body}")" == "${run_one}" ]] ||
  fail "a execução nova não está ativa com migratedFrom: $(jq -c '{lifecycle, migratedFrom}' "${body}")"
ok "execução nova ${run_new} ativa, migratedFrom ${run_one}"

call 200 GET "${board_url}${ws_path_suffix}/${workspace_id}/cards/${card_one}"
[[ "$(jq -r .runId "${body}")" == "${run_new}" ]] || fail "a reserva do cartão está em $(jq -r .runId "${body}"), e não no run novo"
ok "reserva do cartão no run novo"

# NOTE: a superação chega ao task por mensagem (run.migrated.v1), depois de a execução já estar migrada.
old_task_superseded() {
  [[ "$(request GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks?boardId=${board_id}")" == 200 ]] || return 1
  jq -e --arg old "${task_before}" '[.items[] | select(.taskId == $old and .state == "superseded"
    and .successor != null)] | length == 1' "${body}" >/dev/null
}
wait_until "a tarefa antiga ${task_before} ficar superada com sucessora" old_task_superseded
# NOTE: a tarefa nova nasce da execução nova, por mensagem (task.dispatched.v1), depois da migração.
new_task_open() {
  open_task_of "${card_one}" && [[ "${open_task}" != "${task_before}" ]]
}
wait_until "a tarefa nova do cartão ${card_one} abrir" new_task_open
task_new="${open_task}"
call 200 GET "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_new}"
[[ "$(jq -c .candidates "${body}")" == "${candidates_before}" && "${candidates_before}" != "null" && "$(jq -r .dueAt "${body}")" == "${due_before}" ]] ||
  fail "a tarefa nova não tem os candidatos e o prazo da antiga: $(jq -c '{candidates, dueAt}' "${body}")"
ok "tarefa antiga ${task_before} superada; nova ${task_new} aberta com o mesmo responsável e prazo"

call 200 GET "${cards_url}/${card_one}/activity"
[[ "$(jq '[.items[] | select(.type == "run.closed.v1")] | length' "${body}")" == 0 ]] ||
  fail "o cartão registrou run.closed.v1 da execução antiga"
call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/cards/${card_one}/runs"
[[ "$(jq '[.items[] | select(.lifecycle == "active")] | length' "${body}")" == 1 ]] ||
  fail "o cartão não tem uma só execução ativa: $(jq -c '[.items[] | {runId, lifecycle}]' "${body}")"
ok "sem run.closed.v1 da execução antiga; uma só execução ativa no cartão"

command_json 202 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${task_new}/decisions" decide-migrated \
  '{"action":"complete","values":{"f-total":1500,"f-note":"Migrada"},"note":"Conferido na v2"}'
ok "tarefa nova decidida na v2"

wait_until "a aprovação do cartão ${card_one} chegar à caixa de A" approval_in_box_of "${card_one}"
command_as "${approver_token}" 200 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${approval_task}/claims" claim-migrated
command_as "${approver_token}" 202 POST "${task_url}${ws_path_suffix}/${workspace_id}/tasks/${approval_task}/decisions" decide-approval-migrated \
  -H 'Content-Type: application/json' --data '{"action":"complete"}'
ok "aprovação da execução nova decidida por A"

wait_until "a execução nova ${run_new} encerrar" run_is_closed "${run_new}"
call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/runs/${run_new}"
[[ "$(jq -r .closing.cause "${body}")" == completed ]] || fail "a execução nova encerrou com $(jq -r .closing.cause "${body}")"
ok "execução nova na v2 encerrada como completed"
wait_until "o cartão ${card_one} chegar à coluna do marco" card_in_milestone_column "${card_one}"
ok "cartão na coluna ${milestone}"

send_json 202 POST "${batches_url}" "${batch_body}" -H "Idempotency-Key: migration-${run_id}-batch"
[[ "$(jq -r .id "${body}")" == "${batch_id}" ]] || fail "a repetição do lote criou outro lote: $(jq -c . "${body}")"
jq -S . "${body}" > "${work_dir}/batch-again.json"
jq -S . "${work_dir}/batch-first.json" > "${work_dir}/batch-first-sorted.json"
diff -q "${work_dir}/batch-first-sorted.json" "${work_dir}/batch-again.json" >/dev/null ||
  fail "a repetição do lote devolveu outra resposta"
call 200 GET "${run_url}${ws_path_suffix}/${workspace_id}/cards/${card_one}/runs"
[[ "$(jq '[.items[].runId] | unique | length' "${body}")" == 2 ]] ||
  fail "a repetição do lote criou execução nova: $(jq -c '[.items[] | .runId]' "${body}")"
ok "repetição do lote com a mesma Idempotency-Key: mesma resposta, sem execução nova"
ok "smoke da migração concluído"

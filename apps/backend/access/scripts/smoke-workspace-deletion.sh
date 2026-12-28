#!/usr/bin/env bash
# Smoke da exclusão de workspace com uma execução aberta, pela cadeia real no
# Floci (README do access, "Smoke"): abre a execução pelo board, exclui o
# workspace pelo access e confere a execução cancelada pelo run-worker, na
# tabela do run e no Temporal, sem mensagem na DLQ da run-inbox. Na saída, apaga
# o que criou nas tabelas, no bucket e no provedor.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly wait_seconds="${SMOKE_WAIT_SECONDS:-120}"
readonly temporal_namespace="${TEMPORAL_NAMESPACE:-process-platform-local}"
TEMPORAL_ADDRESS="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")"
export TEMPORAL_ADDRESS
suffix="$(date +%s).$$"
readonly suffix
readonly email="access-deletion.${suffix}@example.com"
readonly password='Smoke-Senha-12345'
readonly ws_path="/v1/workspaces"
readonly process_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"review","type":"task","position":{"x":0,"y":120},"data":{"label":"Conferência"}},
{"id":"end","type":"end","position":{"x":40,"y":240},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-review","source":"start","target":"review","sourceHandle":"out","targetHandle":"in"},
{"id":"review-end","source":"review","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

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
task_table="$(ssm_value task/table/name)"
drafts_bucket="$(ssm_value process/drafts-bucket/name)"
inbox_url="$(ssm_value run/inbox-queue/url)"
dlq_url="$(ssm_value run/inbox-dlq/url)"
readonly access_url process_url board_url run_url pool_id access_table process_table board_table run_table task_table
readonly drafts_bucket inbox_url dlq_url
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
access_token=""
person_id=""
workspace_id=""
run=""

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

# WHY: cada gravação de revisão deixa um objeto no bucket, que pode ser versionado;
# só apagar cada versão e cada marcador de exclusão o esvazia.
delete_object_versions() {
  aws_local s3api list-object-versions --bucket "${drafts_bucket}" --prefix "${workspace_id}/" |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws_local s3api delete-object --bucket "${drafts_bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

delete_person() {
  aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"PERSON#${person_id}\"}}" | delete_items "${access_table}"
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}"
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_workspace_items "${process_table}" || true
    delete_workspace_items "${board_table}" || true
    delete_workspace_items "${run_table}" || true
    delete_workspace_items "${task_table}" || true
    delete_workspace_items "${access_table}" || true
    delete_object_versions || true
    aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
      --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" |
      delete_items "${access_table}" || true
  fi
  [[ -z "${person_id}" || "${person_id}" == null ]] || delete_person || true
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

call() {
  local expected="$1" method="$2" url="$3"
  shift 3
  local status
  status="$(curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' \
    -H "Authorization: Bearer ${access_token}" "$@" "${url}")"
  [[ "${status}" == "${expected}" ]] || fail "${method} ${url}: esperado ${expected}, veio ${status} $(head -c 300 "${body}")"
}

send_json() {
  local expected="$1" method="$2" url="$3" json="$4"
  shift 4
  call "${expected}" "${method}" "${url}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

board_command() {
  local expected="$1" method="$2" url="$3" key="$4" json="$5"
  send_json "${expected}" "${method}" "${url}" "${json}" -H "Idempotency-Key: deletion-${suffix}-${key}"
}

wait_until() {
  local deadline=$((SECONDS + wait_seconds))
  until "$@"; do
    ((SECONDS < deadline)) || return 1
    sleep 2
  done
}

run_item() {
  aws_local dynamodb query --table-name "${run_table}" --consistent-read --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"WS#${workspace_id}#RUN#${run}\"}}" |
    jq -c '[.Items[] | select(.lifecycle != null)][0] // empty'
}

run_is_active() {
  [[ "$(run_item | jq -r '.lifecycle.S // empty')" == active ]]
}

run_is_cancelled() {
  local item
  item="$(run_item)"
  [[ "$(jq -r '.lifecycle.S // empty' <<<"${item}")" == closed ]] &&
    [[ "$(jq -r '.closing.S // "{}" | fromjson | .cause' <<<"${item}")" == cancelled ]]
}

outbox_published() {
  aws_local dynamodb scan --table-name "${access_table}" --consistent-read \
    --filter-expression 'workspaceId = :ws AND #type = :type' --expression-attribute-names '{"#type":"type"}' \
    --expression-attribute-values "{\":ws\":{\"S\":\"${workspace_id}\"},\":type\":{\"S\":\"workspace.deleted.v1\"}}" |
    jq -e '.Items[0] | select(. != null) | (.gsi3pk == null and .rejectedAt == null)' >/dev/null
}

worker_handled_deletion() {
  worker_line="$(aws_local logs filter-log-events --log-group-name "${log_group}" --start-time "${deleted_at_ms}" |
    jq -r --arg ws "workspaceId=${workspace_id}" \
      '.events[].message | (fromjson? // {message: .}) | (.message // "") | select(contains($ws))' | head -n 1)"
  [[ -n "${worker_line}" ]]
}

workflow_status() {
  TEMPORAL_NAMESPACE="${temporal_namespace}" bash "${repo_root}/infra/local/scripts/temporal-cli.sh" \
    workflow describe --workflow-id "${run}" -o json |
    jq -r '.workflowExecutionInfo.status'
}

workflow_cancelled() {
  [[ "$(workflow_status)" == WORKFLOW_EXECUTION_STATUS_CANCELED ]]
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

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Exclusão smoke" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Exclusão smoke ${suffix}\"}"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}"
ok "workspace ${workspace_id} criado pelo access"

readonly processes_url="${process_url}${ws_path}/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${process_document}" '{name: "Exclusão smoke", document: $document}')"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: deletion-${suffix}-publish" \
  -H "If-Match: \"${revision}\""
ok "versão 1 do processo ${process_id} publicada"

board_command 201 POST "${board_url}${ws_path}/${workspace_id}/boards" board '{"name":"Exclusão smoke"}'
board_id="$(jq -r .id "${body}")"
readonly board_path="${board_url}${ws_path}/${workspace_id}/boards/${board_id}"
board_command 201 POST "${board_path}/columns" column-inbox '{"name":"Entrada"}'
inbox_column="$(jq -r .id "${body}")"
board_command 201 POST "${board_path}/columns" column-trigger '{"name":"Triagem"}'
trigger_column="$(jq -r .id "${body}")"
board_command 200 PUT "${board_path}/bindings/exclusao" binding "$(jq -cn --arg trigger "${trigger_column}" \
  --arg process "${process_id}" '{triggerColumnId: $trigger, processId: $process, processVersion: 1}')"
board_command 201 POST "${board_path}/cards" card "{\"columnId\":\"${inbox_column}\",\"title\":\"Pedido da exclusão\"}"
card_id="$(jq -r .id "${body}")"
board_command 200 POST "${board_url}${ws_path}/${workspace_id}/cards/${card_id}/moves" move \
  "{\"columnId\":\"${trigger_column}\"}"
run="$(jq -r .runId "${body}")"
[[ -n "${run}" && "${run}" != null ]] || fail "o movimento para a coluna de gatilho não reservou a execução"
ok "cartão movido para Triagem: execução ${run} reservada"

wait_until run_is_active || fail "a execução ${run} não ficou ativa em ${wait_seconds} s"
call 200 GET "${run_url}${ws_path}/${workspace_id}/runs/${run}"
[[ "$(jq -r .lifecycle "${body}")" == active ]] || fail "o run respondeu a execução como $(jq -r .lifecycle "${body}")"
ok "execução ${run} ativa no run e no Temporal ($(workflow_status))"

log_group="$(aws_local ecs describe-task-definition --task-definition run-worker \
  --query 'taskDefinition.containerDefinitions[0].logConfiguration.options."awslogs-group"' --output text)"
dlq_before="$(queue_depth "${dlq_url}")"
deleted_at_ms="$((($(date +%s) - 5) * 1000))"
deleted_at="${SECONDS}"
call 204 DELETE "${access_url}/workspaces/${workspace_id}"
ok "workspace excluído pelo access"

wait_until outbox_published || fail "o workspace.deleted.v1 não foi publicado em ${wait_seconds} s"
ok "o access-consumer publicou o workspace.deleted.v1 ($((SECONDS - deleted_at)) s depois da exclusão)"
worker_line=""
wait_until worker_handled_deletion || fail "o run-worker não registrou a exclusão em ${wait_seconds} s (${log_group})"
[[ "${worker_line}" == *"pedidos=1"* ]] || fail "o run-worker não pediu o cancelamento da execução: ${worker_line}"
ok "o run-worker pediu o cancelamento: ${worker_line}"
wait_until run_is_cancelled || fail "a execução não foi cancelada em ${wait_seconds} s: $(run_item | jq -c '{lifecycle, closing}')"
ok "a execução ${run} ficou encerrada como cancelada na tabela do run ($((SECONDS - deleted_at)) s depois da exclusão)"
wait_until workflow_cancelled || fail "o workflow ${run} está $(workflow_status) no Temporal"
ok "o workflow ${run} está cancelado no Temporal"
wait_until inbox_empty || fail "a run-inbox ainda tem $(queue_depth "${inbox_url}") mensagens"
ok "a run-inbox ficou vazia"
[[ "$(queue_depth "${dlq_url}")" == "${dlq_before}" ]] || fail "a DLQ da run-inbox ganhou mensagem"
ok "nenhuma mensagem nova na DLQ da run-inbox"

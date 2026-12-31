#!/usr/bin/env bash
# Smoke da exclusão de workspace, pela cadeia real no Floci (README do access,
# "Smoke"): abre uma execução pelo board, liga uma automação agendada, um webhook
# e uma entrada externa, exclui o workspace pelo access e confere o evento
# externo recusado, a execução cancelada, a marca local no board, no integration
# e no run, o que tem efeito próprio desligado, a credencial de máquina apagada e
# nenhuma mensagem nova nas DLQs. Na saída, apaga o que criou nas tabelas, no
# bucket e no provedor.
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
integration_url="$(ssm_value integration/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
access_table="$(ssm_value access/table/name)"
process_table="$(ssm_value process/table/name)"
board_table="$(ssm_value board/table/name)"
run_table="$(ssm_value run/table/name)"
task_table="$(ssm_value task/table/name)"
integration_table="$(ssm_value integration/table/name)"
webhooks_secret_prefix="$(ssm_value integration/webhooks-secret-prefix/name)"
status_client_id="$(ssm_value board/cognito-client/id)"
status_secret_arn="$(ssm_value board/cognito-client/secret-arn)"
board_dlq_url="$(ssm_value board/inbox-dlq/url)"
integration_dlq_url="$(ssm_value integration/inbox-dlq/url)"
drafts_bucket="$(ssm_value process/drafts-bucket/name)"
inbox_url="$(ssm_value run/inbox-queue/url)"
dlq_url="$(ssm_value run/inbox-dlq/url)"
readonly access_url process_url board_url run_url pool_id access_table process_table board_table run_table task_table
readonly integration_url integration_table webhooks_secret_prefix status_client_id status_secret_arn
readonly board_dlq_url integration_dlq_url
readonly drafts_bucket inbox_url dlq_url
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
access_token=""
person_id=""
workspace_id=""
run=""
webhook_id=""
inbound_client_id=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_workspace_items() {
  local table="$1"
  aws_local dynamodb scan --table-name "${table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'pk = :workspace OR begins_with(pk, :prefix)' \
    --expression-attribute-values "{\":workspace\":{\"S\":\"WS#${workspace_id}\"},\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" |
    delete_items "${table}"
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
    delete_workspace_items "${integration_table}" || true
    delete_workspace_items "${access_table}" || true
    delete_object_versions || true
    aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
      --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" |
      delete_items "${access_table}" || true
  fi
  [[ -z "${person_id}" || "${person_id}" == null ]] || delete_person || true
  [[ -z "${webhook_id}" ]] || aws_local secretsmanager delete-secret \
    --secret-id "${webhooks_secret_prefix}${workspace_id}/${webhook_id}" --force-delete-without-recovery >/dev/null 2>&1 || true
  [[ -z "${inbound_client_id}" ]] || aws_local cognito-idp delete-user-pool-client --user-pool-id "${pool_id}" \
    --client-id "${inbound_client_id}" >/dev/null 2>&1 || true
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

machine_token() {
  local client_id="$1" client_secret="$2" scope="$3" token_url="$4"
  curl -sS --max-time 30 -X POST "${token_url}" -u "${client_id}:${client_secret}" \
    -d grant_type=client_credentials -d "scope=${scope}" | jq -r '.access_token // empty'
}

status_is() {
  local expected="$1" status
  status="$(curl -sS -o "${body}" -w '%{http_code}' --max-time 60 \
    -H "Authorization: Bearer ${status_token}" "${access_url}/workspaces/${workspace_id}/status")"
  [[ "${status}" == "${expected}" ]] || fail "situação do workspace: esperado ${expected}, veio ${status} $(head -c 300 "${body}")"
}

send_external_event() {
  local attempt="$1"
  curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X POST "${events_url}" \
    -H "Authorization: Bearer ${inbound_token}" -H 'Content-Type: application/json' \
    -H "Idempotency-Key: deletion-${suffix}-${attempt}" --data '{"title":"Pedido depois da exclusão"}'
}

table_item() {
  local table="$1" sort="$2"
  aws_local dynamodb get-item --table-name "${table}" --consistent-read \
    --key "{\"pk\":{\"S\":\"WS#${workspace_id}\"},\"sk\":{\"S\":\"${sort}\"}}" | jq -c '.Item // empty'
}

# WHY: o integration guarda a marca na partição do espaço, e o board e o run, numa partição só dela.
workspace_marked() {
  local table="$1" partition="WS#${workspace_id}#CLOSED"
  if [[ "${table}" == "${integration_table}" ]]; then
    partition="WS#${workspace_id}"
  fi
  [[ -n "$(aws_local dynamodb get-item --table-name "${table}" --consistent-read \
    --key "{\"pk\":{\"S\":\"${partition}\"},\"sk\":{\"S\":\"CLOSED\"}}" | jq -c '.Item // empty')" ]]
}

integration_item_disabled() {
  local sort="$1"
  [[ "$(table_item "${integration_table}" "${sort}" | jq -r '.enabled.BOOL')" == false ]]
}

automation_disabled() {
  aws_local dynamodb scan --table-name "${board_table}" --consistent-read \
    --filter-expression 'automationId = :id AND attribute_exists(enabled)' \
    --expression-attribute-values "{\":id\":{\"S\":\"${automation_id}\"}}" |
    jq -e '[.Items[].enabled.BOOL] | length > 0 and all(. == false)' >/dev/null
}

inbound_client_erased() {
  ! aws_local cognito-idp describe-user-pool-client --user-pool-id "${pool_id}" \
    --client-id "${inbound_client_id}" >/dev/null 2>&1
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
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Exclusão smoke ${suffix}\"}" -H "Idempotency-Key: deletion-${suffix}-access-workspace"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}" -H "Idempotency-Key: deletion-${suffix}-access-member" -H 'If-Match: "0"'
ok "workspace ${workspace_id} criado pelo access"

readonly processes_url="${process_url}${ws_path}/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${process_document}" '{name: "Exclusão smoke", document: $document}')" \
  -H "Idempotency-Key: deletion-${suffix}-process"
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

board_command 201 POST "${board_path}/automations" automation "$(jq -cn --arg column "${inbox_column}" \
  '{name: "Varredura da exclusão", enabled: true,
    trigger: {kind: "schedule", intervalSeconds: 3600, sourceColumnId: $column},
    actions: [{type: "move_card", subject: "EVENT_CARD", target: {kind: "fixed", id: $column}}]}')"
automation_id="$(jq -r .id "${body}")"
readonly integrations_path="${integration_url}${ws_path}/${workspace_id}"
# WHY: nada decide tarefa neste roteiro, então a inscrição nunca envia para fora.
send_json 201 POST "${integrations_path}/webhooks" \
  '{"name":"Exclusão smoke","url":"https://example.com/hook","events":["task.decided.v1"],"enabled":true}' \
  -H "Idempotency-Key: deletion-${suffix}-webhook"
webhook_id="$(jq -r .id "${body}")"
send_json 201 POST "${integrations_path}/inbound-integrations" "$(jq -cn --arg board "${board_id}" \
  --arg column "${inbox_column}" \
  '{name: "Entrada da exclusão", kind: "CREATE_CARD", target: {boardId: $board, columnId: $column}, enabled: true}')" \
  -H "Idempotency-Key: deletion-${suffix}-inbound"
inbound_id="$(jq -r .id "${body}")"
inbound_client_id="$(jq -r .clientId "${body}")"
readonly events_url="${integrations_path}/inbound-integrations/${inbound_id}/events"
inbound_token="$(machine_token "${inbound_client_id}" "$(jq -r .clientSecret "${body}")" \
  process-platform-services/integrations.ingest "$(jq -r .tokenUrl "${body}")")"
[[ -n "${inbound_token}" ]] || fail "o Cognito não emitiu o token da integração de entrada"
ok "automação agendada, webhook e entrada externa ligados"

status_token="$(machine_token "${status_client_id}" \
  "$(aws_local secretsmanager get-secret-value --secret-id "${status_secret_arn}" \
    --query SecretString --output text | jq -r .client_secret)" \
  process-platform-services/workspaces.status "${endpoint}/cognito-idp/oauth2/token")"
[[ -n "${status_token}" ]] || fail "o Cognito não emitiu o token de máquina do board"
status_is 204
ok "o access responde o workspace ativo ao client de máquina do board"

log_group="$(aws_local ecs describe-task-definition --task-definition run-worker \
  --query 'taskDefinition.containerDefinitions[0].logConfiguration.options."awslogs-group"' --output text)"
dlq_before="$(queue_depth "${dlq_url}")"
board_dlq_before="$(queue_depth "${board_dlq_url}")"
integration_dlq_before="$(queue_depth "${integration_dlq_url}")"
deleted_at_ms="$((($(date +%s) - 5) * 1000))"
deleted_at="${SECONDS}"
call 200 GET "${access_url}/workspaces/${workspace_id}"
workspace_revision="$(jq -r .revision "${body}")"
call 204 DELETE "${access_url}/workspaces/${workspace_id}" -H "Idempotency-Key: deletion-${suffix}-access-workspace-delete" \
  -H "If-Match: \"${workspace_revision}\""
ok "workspace excluído pelo access"
status_is 404
[[ "$(jq -r .error.code "${body}")" == not_found ]] || fail "o 404 da situação veio sem o código not_found: $(head -c 300 "${body}")"
ok "o access responde o workspace excluído como not_found"
status="$(send_external_event before-consumption)"
[[ "${status}" == 403 ]] || fail "o evento externo logo após a exclusão: esperado 403, veio ${status} $(head -c 300 "${body}")"
ok "o evento externo é recusado logo depois da exclusão"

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

for table in "${board_table}" "${integration_table}" "${run_table}"; do
  wait_until workspace_marked "${table}" || fail "a tabela ${table} ficou sem a marca do workspace excluído"
done
ok "board, integration e run gravaram a marca do workspace excluído"
wait_until automation_disabled || fail "a automação agendada ${automation_id} continua ligada"
ok "a automação agendada ficou desligada"
wait_until integration_item_disabled "SUB#${webhook_id}" || fail "o webhook ${webhook_id} continua ligado"
wait_until integration_item_disabled "IN#${inbound_id}" || fail "a entrada externa ${inbound_id} continua ligada"
wait_until inbound_client_erased || fail "o app client ${inbound_client_id} continua no Cognito"
ok "webhook e entrada externa desligados e a credencial de máquina apagada"
status="$(send_external_event after-consumption)"
[[ "${status}" == 401 || "${status}" == 403 ]] || fail "o evento externo depois do consumo: veio ${status}"
ok "o evento externo continua recusado (${status})"
[[ "$(queue_depth "${board_dlq_url}")" == "${board_dlq_before}" ]] || fail "a DLQ da board-inbox ganhou mensagem"
[[ "$(queue_depth "${integration_dlq_url}")" == "${integration_dlq_before}" ]] || fail "a DLQ da integration-inbox ganhou mensagem"
ok "nenhuma mensagem nova nas DLQs da board-inbox e da integration-inbox"

#!/usr/bin/env bash
# Sonda do Floci: cria recursos de prefixo `probe-`, confere o que o Floci de
# fato executa e apaga tudo no fim, inclusive sobras de uma rodada interrompida.
# Uso: pnpm nx run infra-local:probe (com o Floci no ar).
set -euo pipefail

export AWS_ENDPOINT_URL="${AWS_ENDPOINT_URL:-http://localhost:4566}"
export AWS_REGION="${AWS_REGION:-us-east-1}"
export AWS_DEFAULT_REGION="$AWS_REGION"
export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"
export AWS_PAGER=""

readonly PROBE_PREFIX="probe-"
readonly PROBE_ACCOUNT_ID="000000000000"
readonly PROBE_ROLE_ARN="arn:aws:iam::${PROBE_ACCOUNT_ID}:role/${PROBE_PREFIX}orchestration"
readonly EXECUTION_TIMEOUT_SECONDS=30

# Pass, Choice e Wait de 5 s: a rota "wait" chega ao fim; qualquer outra cai no
# Default, que falha com Probe.OtherRoute.
readonly PRIMITIVES_DEFINITION='{
  "StartAt": "Prepare",
  "States": {
    "Prepare": {"Type": "Pass", "Parameters": {"route.$": "$.route", "input.$": "$.input"}, "Next": "Route"},
    "Route": {"Type": "Choice", "Choices": [{"Variable": "$.route", "StringEquals": "wait", "Next": "Pause"}], "Default": "OtherRoute"},
    "Pause": {"Type": "Wait", "Seconds": 5, "Next": "Done"},
    "OtherRoute": {"Type": "Fail", "Error": "Probe.OtherRoute", "Cause": "o Choice seguiu o Default"},
    "Done": {"Type": "Pass", "Result": "done", "ResultPath": "$.status", "End": true}
  }
}'
readonly PRIMITIVES_EXPECTED_OUTPUT='{"route":"wait","input":"probe","status":"done"}'
readonly PRIMITIVES_EXPECTED_STATES="Prepare > Route > Pause > Done"
readonly DEFAULT_EXPECTED_STATES="Prepare > Route > OtherRoute"
readonly WAIT_MIN_MS=4500
readonly WAIT_MAX_MS=7000
readonly CALLBACK_OUTPUT='{"approved":true,"by":"probe"}'
readonly CALLBACK_ERROR="Probe.Rejected"
readonly TOKEN_RECEIVE_ATTEMPTS=10
readonly HEARTBEAT_LIMITS='{"TimeoutSeconds":30,"HeartbeatSeconds":2,"Catch":[{"ErrorEquals":["States.HeartbeatTimeout"],"Next":"HeartbeatLost"}]}'
readonly HEARTBEAT_LIMIT_MS=10000
readonly NO_EXTRA_STATES='{}'

# O ramo "left" termina depois do "right": a junção só sai certa se seguir a ordem dos ramos.
readonly PARALLEL_DEFINITION='{
  "StartAt": "Branches",
  "States": {
    "Branches": {"Type": "Parallel", "Next": "Join", "Branches": [
      {"StartAt": "Slow", "States": {
        "Slow": {"Type": "Wait", "Seconds": 2, "Next": "Left"},
        "Left": {"Type": "Pass", "Result": {"branch": "left"}, "End": true}}},
      {"StartAt": "Right", "States": {
        "Right": {"Type": "Pass", "Result": {"branch": "right"}, "End": true}}}
    ]},
    "Join": {"Type": "Pass", "Parameters": {"left.$": "$[0].branch", "right.$": "$[1].branch"}, "End": true}
  }
}'
readonly PARALLEL_EXPECTED_OUTPUT='{"left":"left","right":"right"}'
readonly MAP_ITEMS=10
readonly MAP_MAX_CONCURRENCY=2
readonly MAP_ROUNDS=20
readonly PROBE_JAVA_FUNCTION="${PROBE_JAVA_FUNCTION:-access-local-handler}"
# WHY: "$default" é o nome da rota do API Gateway, e não uma variável.
# shellcheck disable=SC2016
readonly HEALTH_EVENT='{"version":"2.0","routeKey":"$default","rawPath":"/health","rawQueryString":"","headers":{"host":"localhost"},"requestContext":{"http":{"method":"GET","path":"/health","protocol":"HTTP/1.1","sourceIp":"127.0.0.1","userAgent":"probe"},"requestId":"probe","routeKey":"$default","stage":"$default","timeEpoch":0},"isBase64Encoded":false}'
readonly CHILD_DEFINITION='{
  "StartAt": "Work",
  "States": {
    "Work": {"Type": "Wait", "Seconds": 2, "Next": "Done"},
    "Done": {"Type": "Pass", "Result": {"child": "done"}, "End": true}
  }
}'
readonly CHILD_MIN_MS=2000
# WHY: o Floci guarda o nome de execução mesmo depois de apagar e recriar a máquina;
# um nome por rodada deixa a sonda rodar de novo.
VERSIONED_RUN_NAME="${PROBE_PREFIX}run-$(date +%s)"
readonly VERSIONED_RUN_NAME
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
readonly SCRIPT_DIR
readonly PROBE_WORK_DIR="${SCRIPT_DIR}/../../../tmp/probe"
readonly STREAM_TABLE="${PROBE_PREFIX}stream"
readonly RECORDER_FUNCTION="${PROBE_PREFIX}recorder"
readonly RECORDER_LOG_GROUP="/aws/lambda/${RECORDER_FUNCTION}"
readonly STREAM_WAIT_SECONDS=60
readonly TTL_WAIT_SECONDS=15
readonly EVENT_BUS="${PROBE_PREFIX}bus"
readonly SCHEDULE_NAME="${PROBE_PREFIX}every-minute"
readonly SCHEDULE_MIN_FIRINGS=2
readonly SCHEDULE_WAIT_SECONDS=200
readonly SCHEDULE_RULE_NAME="${PROBE_PREFIX}rule-every-minute"
readonly ECS_CLUSTER="${PROBE_PREFIX}cluster"
readonly ECS_TASK_FAMILY="${PROBE_PREFIX}floci-reach"
# Tag e digest do índice multi-arch, a mesma imagem do floci-bootstrap do compose.
readonly ECS_TASK_IMAGE="docker.io/amazon/aws-cli:2.40.3@sha256:33a16c53ea442e918b58df67301ad76a8fb57082c39f7e78753b898c3f3e87c2"
readonly ECS_TASK_WAIT_SECONDS=120
readonly NATIVE_EVENT_WAIT_SECONDS=20
readonly AUTHORIZER_FUNCTION="${PROBE_PREFIX}authorizer"
readonly WEBSOCKET_STAGE="probe"
readonly WEBSOCKET_PUSH="probe-push"
readonly WEBSOCKET_CLIENT_MS=8000
readonly WEBSOCKET_EVENT_WAIT_SECONDS=20
readonly SECRET_NAME="${PROBE_PREFIX}secret"
readonly SECRET_VALUE='{"token":"probe-value"}'

RESULTS=()
FAILURES=0
VERSIONED_EXECUTION=""

# WHY: a sonda cria e apaga recursos; apontada para uma conta real, apagaria
# qualquer coisa com o prefixo. Só endpoints locais são aceitos.
require_local_endpoint() {
  case "$AWS_ENDPOINT_URL" in
  http://localhost:* | http://127.0.0.1:* | http://floci:*) ;;
  *)
    echo "ERRO: a sonda só roda contra o Floci local; AWS_ENDPOINT_URL=${AWS_ENDPOINT_URL}" >&2
    exit 1
    ;;
  esac
}

# WHY: sem timeout explícito, uma conexão travada prende a sonda indefinidamente.
awsl() {
  aws --cli-connect-timeout 5 --cli-read-timeout 30 "$@"
}

require_floci_up() {
  if ! curl -fsS --connect-timeout 3 --max-time 10 "${AWS_ENDPOINT_URL}/_floci/health" >/dev/null; then
    echo "ERRO: Floci fora do ar em ${AWS_ENDPOINT_URL}; rode pnpm nx run infra-local:up" >&2
    exit 1
  fi
}

readonly OUTCOME_EXECUTES="executa"
readonly OUTCOME_RESPONDS="responde"
readonly OUTCOME_FAILS="falha"
readonly STATUS_SUCCEEDED="SUCCEEDED"

# Registra o resultado de uma verificação: executa, só responde ou falha.
record() {
  local check="$1" outcome="$2" detail="$3"
  RESULTS+=("${check}|${outcome}|${detail}")
  if [[ "$outcome" == "$OUTCOME_FAILS" ]]; then
    FAILURES=$((FAILURES + 1))
  fi
  print_result_line "$check" "$outcome" "$detail"
}

# WHY: o printf do bash alinha por bytes; o nome com acento sairia desalinhado.
print_result_line() {
  local check="$1" outcome="$2" detail="$3"
  local padding=$((44 - ${#check}))
  ((padding < 1)) && padding=1
  printf '  %s%*s %-12s %s\n' "$check" "$padding" '' "$outcome" "$detail"
}

list_probe_state_machines() {
  awsl stepfunctions list-state-machines \
    --query "stateMachines[?starts_with(name, '${PROBE_PREFIX}')].stateMachineArn" \
    --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_queues() {
  awsl sqs list-queues --queue-name-prefix "$PROBE_PREFIX" \
    --query 'QueueUrls' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_tables() {
  awsl dynamodb list-tables \
    --query "TableNames[?starts_with(@, '${PROBE_PREFIX}')]" \
    --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_functions() {
  awsl lambda list-functions \
    --query "Functions[?starts_with(FunctionName, '${PROBE_PREFIX}')].FunctionName" \
    --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_log_groups() {
  awsl logs describe-log-groups --log-group-name-prefix "/aws/lambda/${PROBE_PREFIX}" \
    --query 'logGroups[].logGroupName' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

delete_probe_function() {
  local function_name="$1" mapping
  while read -r mapping; do
    [[ -n "$mapping" && "$mapping" != "None" ]] && awsl lambda delete-event-source-mapping --uuid "$mapping" >/dev/null 2>&1 || true
  done < <(awsl lambda list-event-source-mappings --function-name "$function_name" \
    --query 'EventSourceMappings[].UUID' --output text 2>/dev/null | tr '\t' '\n')
  awsl lambda delete-function --function-name "$function_name" >/dev/null 2>&1 || true
}

list_probe_schedules() {
  awsl scheduler list-schedules --name-prefix "$PROBE_PREFIX" \
    --query 'Schedules[].Name' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_event_buses() {
  awsl events list-event-buses --name-prefix "$PROBE_PREFIX" \
    --query 'EventBuses[].Name' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_clusters() {
  awsl ecs list-clusters --query 'clusterArns' --output text | tr '\t' '\n' |
    grep "cluster/${PROBE_PREFIX}" || true
}

list_probe_task_definitions() {
  awsl ecs list-task-definitions --family-prefix "$PROBE_PREFIX" --status ACTIVE \
    --query 'taskDefinitionArns' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

# Lista as regras "barramento<TAB>regra" com o prefixo, no padrão e nos barramentos da sonda.
list_probe_rules() {
  local bus
  for bus in default $(list_probe_event_buses); do
    awsl events list-rules --event-bus-name "$bus" --name-prefix "$PROBE_PREFIX" \
      --query 'Rules[].Name' --output text | tr '\t' '\n' | grep -v '^None$' |
      sed "s/^/${bus}\t/" || true
  done
}

delete_probe_rule() {
  local bus="$1" rule="$2" target_ids=()
  read -ra target_ids < <(awsl events list-targets-by-rule --event-bus-name "$bus" --rule "$rule" \
    --query 'Targets[].Id' --output text 2>/dev/null | grep -v '^None$' || true)
  if ((${#target_ids[@]} > 0)); then
    awsl events remove-targets --event-bus-name "$bus" --rule "$rule" --ids "${target_ids[@]}" >/dev/null 2>&1 || true
  fi
  awsl events delete-rule --event-bus-name "$bus" --name "$rule" >/dev/null 2>&1 || true
}

list_probe_apis() {
  awsl apigatewayv2 get-apis --query "Items[?starts_with(Name, '${PROBE_PREFIX}')].ApiId" \
    --output text | tr '\t' '\n' | grep -v '^None$' || true
}

list_probe_secrets() {
  awsl secretsmanager list-secrets --filters "Key=name,Values=${PROBE_PREFIX}" \
    --query 'SecretList[].Name' --output text | tr '\t' '\n' | grep -v '^None$' || true
}

# Apaga todo recurso com o prefixo da sonda. Rodar de novo não muda nada.
delete_probe_resources() {
  local arn url table function_name log_group schedule bus rule api secret cluster task_definition
  while read -r task_definition; do
    [[ -n "$task_definition" ]] && awsl ecs deregister-task-definition \
      --task-definition "$task_definition" >/dev/null 2>&1 || true
  done < <(list_probe_task_definitions)
  while read -r cluster; do
    [[ -n "$cluster" ]] && awsl ecs delete-cluster --cluster "$cluster" >/dev/null 2>&1 || true
  done < <(list_probe_clusters)
  while read -r api; do
    [[ -n "$api" ]] && awsl apigatewayv2 delete-api --api-id "$api" >/dev/null 2>&1 || true
  done < <(list_probe_apis)
  while read -r secret; do
    [[ -n "$secret" ]] && awsl secretsmanager delete-secret --secret-id "$secret" \
      --force-delete-without-recovery >/dev/null 2>&1 || true
  done < <(list_probe_secrets)
  while read -r schedule; do
    [[ -n "$schedule" ]] && awsl scheduler delete-schedule --name "$schedule" >/dev/null 2>&1 || true
  done < <(list_probe_schedules)
  while IFS=$'\t' read -r bus rule; do
    [[ -n "$rule" ]] && delete_probe_rule "$bus" "$rule"
  done < <(list_probe_rules)
  while read -r bus; do
    [[ -n "$bus" ]] && awsl events delete-event-bus --name "$bus" >/dev/null 2>&1 || true
  done < <(list_probe_event_buses)
  while read -r function_name; do
    [[ -n "$function_name" ]] && delete_probe_function "$function_name"
  done < <(list_probe_functions)
  while read -r log_group; do
    [[ -n "$log_group" ]] && awsl logs delete-log-group --log-group-name "$log_group" >/dev/null 2>&1 || true
  done < <(list_probe_log_groups)
  while read -r arn; do
    [[ -n "$arn" ]] && awsl stepfunctions delete-state-machine --state-machine-arn "$arn" >/dev/null 2>&1 || true
  done < <(list_probe_state_machines)
  while read -r url; do
    [[ -n "$url" ]] && awsl sqs delete-queue --queue-url "$url" >/dev/null 2>&1 || true
  done < <(list_probe_queues)
  while read -r table; do
    [[ -n "$table" ]] && awsl dynamodb delete-table --table-name "$table" >/dev/null 2>&1 || true
  done < <(list_probe_tables)
}

count_probe_resources() {
  local machines queues tables functions log_groups schedules rules buses apis secrets clusters task_definitions
  machines=$(list_probe_state_machines | grep -c . || true)
  queues=$(list_probe_queues | grep -c . || true)
  tables=$(list_probe_tables | grep -c . || true)
  functions=$(list_probe_functions | grep -c . || true)
  log_groups=$(list_probe_log_groups | grep -c . || true)
  schedules=$(list_probe_schedules | grep -c . || true)
  rules=$(list_probe_rules | grep -c . || true)
  buses=$(list_probe_event_buses | grep -c . || true)
  apis=$(list_probe_apis | grep -c . || true)
  secrets=$(list_probe_secrets | grep -c . || true)
  clusters=$(list_probe_clusters | grep -c . || true)
  task_definitions=$(list_probe_task_definitions | grep -c . || true)
  echo "$((machines + queues + tables + functions + log_groups + schedules + rules + buses + apis + secrets + clusters + task_definitions))"
}

probe_create_state_machine() {
  local name="${PROBE_PREFIX}lifecycle" arn
  local definition='{"StartAt":"Done","States":{"Done":{"Type":"Pass","End":true}}}'
  if arn=$(awsl stepfunctions create-state-machine --name "$name" \
    --definition "$definition" --role-arn "$PROBE_ROLE_ARN" \
    --query stateMachineArn --output text 2>&1); then
    record "stepfunctions: criar máquina" "$OUTCOME_RESPONDS" "$arn"
  else
    record "stepfunctions: criar máquina" "$OUTCOME_FAILS" "$arn"
  fi
}

probe_create_queue() {
  local name="${PROBE_PREFIX}lifecycle" url
  if url=$(awsl sqs create-queue --queue-name "$name" --query QueueUrl --output text 2>&1); then
    record "sqs: criar fila" "$OUTCOME_RESPONDS" "$url"
  else
    record "sqs: criar fila" "$OUTCOME_FAILS" "$url"
  fi
}

probe_create_table() {
  local name="${PROBE_PREFIX}lifecycle" status
  if status=$(awsl dynamodb create-table --table-name "$name" \
    --attribute-definitions AttributeName=pk,AttributeType=S \
    --key-schema AttributeName=pk,KeyType=HASH \
    --billing-mode PAY_PER_REQUEST \
    --query TableDescription.TableStatus --output text 2>&1); then
    record "dynamodb: criar tabela" "$OUTCOME_RESPONDS" "status ${status}"
  else
    record "dynamodb: criar tabela" "$OUTCOME_FAILS" "$status"
  fi
}

probe_cleanup_leaves_nothing() {
  delete_probe_resources
  local remaining
  remaining=$(count_probe_resources)
  if [[ "$remaining" -eq 0 ]]; then
    record "limpeza: zero recursos ${PROBE_PREFIX}" "$OUTCOME_EXECUTES" "todos os tipos que a sonda cria"
  else
    record "limpeza: zero recursos ${PROBE_PREFIX}" "$OUTCOME_FAILS" "${remaining} recurso(s) restante(s)"
  fi
}

start_probe_execution() {
  local machine_arn="$1" input="$2"
  awsl stepfunctions start-execution --state-machine-arn "$machine_arn" \
    --input "$input" --query executionArn --output text
}

# Devolve o status final da execução; RUNNING se o limite de espera acabar antes.
wait_execution_end() {
  local execution_arn="$1" status
  local deadline=$((SECONDS + EXECUTION_TIMEOUT_SECONDS))
  while true; do
    status=$(awsl stepfunctions describe-execution --execution-arn "$execution_arn" \
      --query status --output text)
    if [[ "$status" != "RUNNING" || $SECONDS -ge $deadline ]]; then
      echo "$status"
      return
    fi
    sleep 1
  done
}

execution_history() {
  local execution_arn="$1"
  awsl stepfunctions get-execution-history --execution-arn "${execution_arn}" --output json
}

# Lê o histórico na entrada e devolve os estados na ordem em que entraram.
entered_states() {
  jq -r '[.events[] | select(.type | endswith("StateEntered"))
    | .stateEnteredEventDetails.name] | join(" > ")'
}

# Lê o histórico na entrada e devolve, em ms, quanto o estado Wait durou; -1 sem o par de eventos.
wait_duration_ms() {
  local entered exited
  read -r entered exited < <(jq -r '[
    (first(.events[] | select(.type == "WaitStateEntered")) | .timestamp) // "",
    (first(.events[] | select(.type == "WaitStateExited")) | .timestamp) // ""
  ] | @tsv')
  if [[ -z "$entered" || -z "$exited" ]]; then
    echo -1
    return
  fi
  echo $(($(date -d "$exited" +%s%3N) - $(date -d "$entered" +%s%3N)))
}

same_json() {
  local actual="$1" expected="$2"
  jq -en --argjson actual "$actual" --argjson expected "$expected" \
    '$actual == $expected' >/dev/null 2>&1
}

check_primitives_success() {
  local execution="$1" status output history states elapsed
  status=$(wait_execution_end "$execution")
  output=$(awsl stepfunctions describe-execution --execution-arn "$execution" \
    --query output --output text)
  if [[ "$status" == "$STATUS_SUCCEEDED" ]] && same_json "$output" "$PRIMITIVES_EXPECTED_OUTPUT"; then
    record "stepfunctions: Pass, Choice e Wait" "$OUTCOME_EXECUTES" "SUCCEEDED, saída ${output}"
  else
    record "stepfunctions: Pass, Choice e Wait" "$OUTCOME_FAILS" "status ${status}, saída ${output}"
  fi

  history=$(execution_history "$execution")
  elapsed=$(wait_duration_ms <<<"$history")
  if ((elapsed >= WAIT_MIN_MS && elapsed <= WAIT_MAX_MS)); then
    record "stepfunctions: Wait de 5 s" "$OUTCOME_EXECUTES" "${elapsed} ms"
  else
    record "stepfunctions: Wait de 5 s" "$OUTCOME_FAILS" "${elapsed} ms (esperado ${WAIT_MIN_MS} a ${WAIT_MAX_MS})"
  fi

  states=$(entered_states <<<"$history")
  if [[ "$states" == "$PRIMITIVES_EXPECTED_STATES" ]]; then
    record "stepfunctions: histórico em ordem" "$OUTCOME_EXECUTES" "$states"
  else
    record "stepfunctions: histórico em ordem" "$OUTCOME_FAILS" "${states:-vazio}"
  fi
}

check_primitives_default() {
  local execution="$1" status error states
  status=$(wait_execution_end "$execution")
  error=$(awsl stepfunctions describe-execution --execution-arn "$execution" \
    --query error --output text)
  states=$(execution_history "$execution" | entered_states)
  if [[ "$status" == "FAILED" && "$error" == "Probe.OtherRoute" && "$states" == "$DEFAULT_EXPECTED_STATES" ]]; then
    record "stepfunctions: Choice segue o Default" "$OUTCOME_EXECUTES" "FAILED ${error}: ${states}"
  else
    record "stepfunctions: Choice segue o Default" "$OUTCOME_FAILS" "status ${status}, erro ${error}, estados ${states:-vazio}"
  fi
}

probe_stepfunctions_primitives() {
  local machine success other
  if ! machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}primitives" \
    --type STANDARD --definition "$PRIMITIVES_DEFINITION" --role-arn "$PROBE_ROLE_ARN" \
    --query stateMachineArn --output text 2>&1); then
    record "stepfunctions: Pass, Choice e Wait" "$OUTCOME_FAILS" "$machine"
    return
  fi
  if ! success=$(start_probe_execution "$machine" '{"route":"wait","input":"probe"}' 2>&1) ||
    ! other=$(start_probe_execution "$machine" '{"route":"other","input":"probe"}' 2>&1); then
    record "stepfunctions: Pass, Choice e Wait" "$OUTCOME_FAILS" "${success:-} ${other:-}"
    return
  fi
  check_primitives_success "$success"
  check_primitives_default "$other"
}

# Máquina com um Task que manda o token para a fila e espera a resposta. "limits"
# entra no Task (ex.: {"TimeoutSeconds":3}); "extra_states", ao lado dele.
callback_definition() {
  local queue_url="$1" limits="$2" extra_states="${3:-$NO_EXTRA_STATES}"
  jq -nc --arg queue "$queue_url" --argjson limits "$limits" --argjson extra "$extra_states" '{
    StartAt: "Ask",
    States: ({Ask: ({
      Type: "Task",
      Resource: "arn:aws:states:::sqs:sendMessage.waitForTaskToken",
      Parameters: {QueueUrl: $queue, MessageBody: {"token.$": "$$.Task.Token", "case.$": "$.case"}},
      End: true
    } + $limits)} + $extra)
  }'
}

create_callback_machine() {
  local name="$1" queue_url="$2" limits="$3" extra_states="${4:-$NO_EXTRA_STATES}"
  awsl stepfunctions create-state-machine --name "$name" --type STANDARD \
    --definition "$(callback_definition "$queue_url" "$limits" "$extra_states")" \
    --role-arn "$PROBE_ROLE_ARN" --query stateMachineArn --output text
}

execution_duration_ms() {
  local execution_arn="$1" started stopped
  read -r started stopped < <(awsl stepfunctions describe-execution --execution-arn "$execution_arn" \
    --query '[startDate,stopDate]' --output text)
  echo $(($(date -d "$stopped" +%s%3N) - $(date -d "$started" +%s%3N)))
}

# WHY: na AWS, o heartbeat vencido é reportado como States.Timeout; o nome
# States.HeartbeatTimeout só existe para Catch e Retry. A prova é o Catch pegar
# a falha bem antes do TimeoutSeconds.
check_heartbeat_caught() {
  local execution="$1" status output elapsed
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  elapsed=$(execution_duration_ms "$execution")
  if [[ "$status" == "$STATUS_SUCCEEDED" ]] && ((elapsed < HEARTBEAT_LIMIT_MS)); then
    record "stepfunctions: token sem heartbeat" "$OUTCOME_EXECUTES" "Catch de States.HeartbeatTimeout em ${elapsed} ms: ${output}"
  else
    record "stepfunctions: token sem heartbeat" "$OUTCOME_FAILS" "fim ${status} em ${elapsed} ms, saída ${output}"
  fi
}

# Lê a fila até achar a mensagem do caso pedido e devolve o token dela. As
# mensagens lidas são apagadas, inclusive as de outros casos, que a sonda não usa.
receive_token() {
  local queue_url="$1" wanted_case="$2" attempt messages token
  for ((attempt = 1; attempt <= TOKEN_RECEIVE_ATTEMPTS; attempt++)); do
    messages=$(awsl sqs receive-message --queue-url "$queue_url" \
      --max-number-of-messages 10 --wait-time-seconds 2 --output json)
    token=$(jq -r --arg c "$wanted_case" \
      '[.Messages[]?.Body | fromjson | select(.case == $c) | .token] | first // empty' <<<"$messages")
    delete_received_messages "$queue_url" "$messages"
    if [[ -n "$token" ]]; then
      echo "$token"
      return
    fi
  done
  return 1
}

delete_received_messages() {
  local queue_url="$1" messages="$2" receipt
  while read -r receipt; do
    [[ -n "$receipt" ]] && awsl sqs delete-message --queue-url "$queue_url" \
      --receipt-handle "$receipt" >/dev/null
  done < <(jq -r '.Messages[]?.ReceiptHandle' <<<"$messages")
}

execution_field() {
  local execution_arn="$1" field="$2"
  awsl stepfunctions describe-execution --execution-arn "$execution_arn" \
    --query "$field" --output text
}

check_callback_success() {
  local machine="$1" queue_url="$2" execution token waiting status output
  execution=$(start_probe_execution "$machine" '{"case":"success"}')
  if ! token=$(receive_token "$queue_url" success); then
    record "stepfunctions: token com SendTaskSuccess" "$OUTCOME_FAILS" "nenhuma mensagem com o token na fila"
    return
  fi
  waiting=$(execution_field "$execution" status)
  awsl stepfunctions send-task-success --task-token "$token" --task-output "$CALLBACK_OUTPUT" >/dev/null
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  if [[ "$waiting" == "RUNNING" && "$status" == "$STATUS_SUCCEEDED" ]] && same_json "$output" "$CALLBACK_OUTPUT"; then
    record "stepfunctions: token com SendTaskSuccess" "$OUTCOME_EXECUTES" "RUNNING até a resposta, depois SUCCEEDED com ${output}"
  else
    record "stepfunctions: token com SendTaskSuccess" "$OUTCOME_FAILS" "esperando ${waiting}, fim ${status}, saída ${output}"
  fi
}

check_callback_failure() {
  local machine="$1" queue_url="$2" execution token status error
  execution=$(start_probe_execution "$machine" '{"case":"failure"}')
  if ! token=$(receive_token "$queue_url" failure); then
    record "stepfunctions: token com SendTaskFailure" "$OUTCOME_FAILS" "nenhuma mensagem com o token na fila"
    return
  fi
  awsl stepfunctions send-task-failure --task-token "$token" --error "$CALLBACK_ERROR" \
    --cause "recusado pela sonda" >/dev/null
  status=$(wait_execution_end "$execution")
  error=$(execution_field "$execution" error)
  if [[ "$status" == "FAILED" && "$error" == "$CALLBACK_ERROR" ]]; then
    record "stepfunctions: token com SendTaskFailure" "$OUTCOME_EXECUTES" "FAILED com ${error}"
  else
    record "stepfunctions: token com SendTaskFailure" "$OUTCOME_FAILS" "fim ${status}, erro ${error}"
  fi
}

check_execution_error() {
  local check="$1" execution="$2" expected_error="$3" status error
  status=$(wait_execution_end "$execution")
  error=$(execution_field "$execution" error)
  if [[ "$status" == "FAILED" && "$error" == "$expected_error" ]]; then
    record "$check" "$OUTCOME_EXECUTES" "FAILED com ${error}"
  else
    record "$check" "$OUTCOME_FAILS" "fim ${status}, erro ${error} (esperado ${expected_error})"
  fi
}

probe_stepfunctions_callback() {
  local queue_url answered short_timeout no_heartbeat timeout_run heartbeat_run
  if ! queue_url=$(awsl sqs create-queue --queue-name "${PROBE_PREFIX}callback" \
    --query QueueUrl --output text 2>&1) ||
    ! answered=$(create_callback_machine "${PROBE_PREFIX}callback" "$queue_url" '{"TimeoutSeconds":20}' 2>&1) ||
    ! short_timeout=$(create_callback_machine "${PROBE_PREFIX}callback-timeout" "$queue_url" '{"TimeoutSeconds":3}' 2>&1) ||
    ! no_heartbeat=$(create_callback_machine "${PROBE_PREFIX}callback-heartbeat" "$queue_url" \
      "$HEARTBEAT_LIMITS" '{"HeartbeatLost":{"Type":"Pass","End":true}}' 2>&1); then
    record "stepfunctions: callback por token" "$OUTCOME_FAILS" "${queue_url:-} ${answered:-} ${short_timeout:-} ${no_heartbeat:-}"
    return
  fi
  timeout_run=$(start_probe_execution "$short_timeout" '{"case":"timeout"}')
  heartbeat_run=$(start_probe_execution "$no_heartbeat" '{"case":"heartbeat"}')
  check_callback_success "$answered" "$queue_url"
  check_callback_failure "$answered" "$queue_url"
  check_execution_error "stepfunctions: token sem resposta" "$timeout_run" "States.Timeout"
  check_heartbeat_caught "$heartbeat_run"
}

probe_stepfunctions_parallel() {
  local machine execution status output
  if ! machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}parallel" \
    --type STANDARD --definition "$PARALLEL_DEFINITION" --role-arn "$PROBE_ROLE_ARN" \
    --query stateMachineArn --output text 2>&1) ||
    ! execution=$(start_probe_execution "$machine" '{}' 2>&1); then
    record "stepfunctions: Parallel com junção" "$OUTCOME_FAILS" "${machine:-} ${execution:-}"
    return
  fi
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  if [[ "$status" == "$STATUS_SUCCEEDED" ]] && same_json "$output" "$PARALLEL_EXPECTED_OUTPUT"; then
    record "stepfunctions: Parallel com junção" "$OUTCOME_EXECUTES" "saídas na ordem dos ramos: ${output}"
  else
    record "stepfunctions: Parallel com junção" "$OUTCOME_FAILS" "fim ${status}, saída ${output}"
  fi
}

map_definition() {
  local queue_url="$1"
  jq -nc --arg queue "$queue_url" --argjson max "$MAP_MAX_CONCURRENCY" '{
    StartAt: "Items",
    States: {Items: {
      Type: "Map", ItemsPath: "$.items", MaxConcurrency: $max, End: true,
      ItemProcessor: {StartAt: "Ask", States: {Ask: {
        Type: "Task", TimeoutSeconds: 60, End: true,
        Resource: "arn:aws:states:::sqs:sendMessage.waitForTaskToken",
        Parameters: {QueueUrl: $queue, MessageBody: {"token.$": "$$.Task.Token", "item.$": "$"}}
      }}}
    }}
  }'
}

# Lê a fila duas vezes antes de responder, para dar tempo de o Map soltar mais
# itens do que deveria; devolve as mensagens lidas, uma por linha.
receive_pending_messages() {
  local queue_url="$1" wait_seconds
  for wait_seconds in 2 1; do
    awsl sqs receive-message --queue-url "$queue_url" --max-number-of-messages 10 \
      --wait-time-seconds "$wait_seconds" --output json | jq -c '.Messages[]?'
  done
}

answer_map_messages() {
  local queue_url="$1" messages="$2" message token item
  while read -r message; do
    [[ -z "$message" ]] && continue
    token=$(jq -r '.Body | fromjson | .token' <<<"$message")
    item=$(jq -c '.Body | fromjson | .item' <<<"$message")
    awsl stepfunctions send-task-success --task-token "$token" \
      --task-output "{\"item\":${item}}" >/dev/null
    awsl sqs delete-message --queue-url "$queue_url" \
      --receipt-handle "$(jq -r '.ReceiptHandle' <<<"$message")" >/dev/null
  done <<<"$messages"
}

probe_stepfunctions_map() {
  local queue_url machine execution items round messages pending
  local most_pending=0 answered=0 status output expected
  items=$(jq -nc --argjson n "$MAP_ITEMS" '[range($n)]')
  if ! queue_url=$(awsl sqs create-queue --queue-name "${PROBE_PREFIX}map" \
    --query QueueUrl --output text 2>&1) ||
    ! machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}map" --type STANDARD \
      --definition "$(map_definition "$queue_url")" --role-arn "$PROBE_ROLE_ARN" \
      --query stateMachineArn --output text 2>&1) ||
    ! execution=$(start_probe_execution "$machine" "{\"items\":${items}}" 2>&1); then
    record "stepfunctions: Map com MaxConcurrency" "$OUTCOME_FAILS" "${queue_url:-} ${machine:-} ${execution:-}"
    return
  fi
  for ((round = 1; round <= MAP_ROUNDS && answered < MAP_ITEMS; round++)); do
    messages=$(receive_pending_messages "$queue_url")
    pending=$(grep -c . <<<"$messages" || true)
    ((pending > most_pending)) && most_pending=$pending
    answer_map_messages "$queue_url" "$messages"
    answered=$((answered + pending))
  done
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  expected=$(jq -c '[.[] | {item: .}]' <<<"$items")
  if [[ "$status" == "$STATUS_SUCCEEDED" ]] && ((most_pending <= MAP_MAX_CONCURRENCY && answered == MAP_ITEMS)) &&
    same_json "$output" "$expected"; then
    record "stepfunctions: Map com MaxConcurrency" "$OUTCOME_EXECUTES" "${MAP_ITEMS} itens, no máximo ${most_pending} tokens pendentes, saída na ordem"
  else
    record "stepfunctions: Map com MaxConcurrency" "$OUTCOME_FAILS" "fim ${status}, máximo ${most_pending} pendentes, ${answered} respondidos, saída ${output}"
  fi
}

# Espera um token e marca na saída a versão da definição que terminou a execução.
versioned_definition() {
  local queue_url="$1" version="$2"
  jq -nc --arg queue "$queue_url" --arg version "$version" '{
    StartAt: "Ask",
    States: {
      Ask: {
        Type: "Task", TimeoutSeconds: 60, ResultPath: "$.answer", Next: "Mark",
        Resource: "arn:aws:states:::sqs:sendMessage.waitForTaskToken",
        Parameters: {QueueUrl: $queue, MessageBody: {"token.$": "$$.Task.Token", "case.$": "$.case"}}
      },
      Mark: {Type: "Pass", Result: $version, ResultPath: "$.version", End: true}
    }
  }'
}

check_idempotent_start() {
  local version_arn="$1" first second
  first=$(start_probe_execution_named "$version_arn" "$VERSIONED_RUN_NAME" '{"case":"versioned"}')
  second=$(start_probe_execution_named "$version_arn" "$VERSIONED_RUN_NAME" '{"case":"versioned"}' 2>&1 || true)
  if [[ -n "$first" && "$first" == "$second" ]]; then
    record "stepfunctions: nome repetido, aberta" "$OUTCOME_EXECUTES" "a mesma execução"
  else
    record "stepfunctions: nome repetido, aberta" "$OUTCOME_FAILS" "primeira ${first}, segunda ${second}"
  fi
  VERSIONED_EXECUTION="$first"
}

start_probe_execution_named() {
  local machine_arn="$1" name="$2" input="$3"
  awsl stepfunctions start-execution --state-machine-arn "$machine_arn" --name "$name" \
    --input "$input" --query executionArn --output text
}

check_version_survives_update() {
  local machine="$1" queue_url="$2" execution token status version
  execution="$VERSIONED_EXECUTION"
  awsl stepfunctions update-state-machine --state-machine-arn "$machine" \
    --definition "$(versioned_definition "$queue_url" v2)" >/dev/null
  if ! token=$(receive_token "$queue_url" versioned); then
    record "stepfunctions: versão 1 após o update" "$OUTCOME_FAILS" "nenhuma mensagem com o token na fila"
    return
  fi
  awsl stepfunctions send-task-success --task-token "$token" --task-output '{}' >/dev/null
  status=$(wait_execution_end "$execution")
  version=$(execution_field "$execution" output | jq -r '.version' 2>/dev/null || true)
  if [[ "$status" == "$STATUS_SUCCEEDED" && "$version" == "v1" ]]; then
    record "stepfunctions: versão 1 após o update" "$OUTCOME_EXECUTES" "terminou com a definição v1"
  else
    record "stepfunctions: versão 1 após o update" "$OUTCOME_FAILS" "fim ${status}, versão ${version:-ausente}"
  fi
}

check_closed_name_rejected() {
  local version_arn="$1" answer
  if answer=$(start_probe_execution_named "$version_arn" "$VERSIONED_RUN_NAME" '{"case":"versioned"}' 2>&1); then
    record "stepfunctions: nome repetido, encerrada" "$OUTCOME_FAILS" "aceitou de novo: ${answer}"
  elif [[ "$answer" == *ExecutionAlreadyExists* ]]; then
    record "stepfunctions: nome repetido, encerrada" "$OUTCOME_EXECUTES" "ExecutionAlreadyExists"
  else
    record "stepfunctions: nome repetido, encerrada" "$OUTCOME_FAILS" "$answer"
  fi
}

probe_stepfunctions_versions() {
  local queue_url machine revision version_arn
  if ! queue_url=$(awsl sqs create-queue --queue-name "${PROBE_PREFIX}versions" \
    --query QueueUrl --output text 2>&1) ||
    ! machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}versions" --type STANDARD \
      --definition "$(versioned_definition "$queue_url" v1)" --role-arn "$PROBE_ROLE_ARN" \
      --query stateMachineArn --output text 2>&1) ||
    ! revision=$(awsl stepfunctions describe-state-machine --state-machine-arn "$machine" \
      --query revisionId --output text 2>&1) ||
    ! version_arn=$(awsl stepfunctions publish-state-machine-version --state-machine-arn "$machine" \
      --revision-id "$revision" --query stateMachineVersionArn --output text 2>&1); then
    record "stepfunctions: publicar versão" "$OUTCOME_FAILS" "${queue_url:-} ${machine:-} ${revision:-} ${version_arn:-}"
    return
  fi
  record "stepfunctions: publicar versão" "$OUTCOME_EXECUTES" "$version_arn"
  check_idempotent_start "$version_arn"
  check_version_survives_update "$machine" "$queue_url"
  check_closed_name_rejected "$version_arn"
}

probe_stepfunctions_lambda() {
  local definition machine execution status output
  definition=$(jq -nc --arg fn "$PROBE_JAVA_FUNCTION" --argjson event "$HEALTH_EVENT" '{
    StartAt: "Invoke",
    States: {Invoke: {
      Type: "Task", Resource: "arn:aws:states:::lambda:invoke", End: true,
      Parameters: {FunctionName: $fn, Payload: $event},
      ResultSelector: {"statusCode.$": "$.Payload.statusCode"}
    }}
  }')
  if ! awsl lambda get-function --function-name "$PROBE_JAVA_FUNCTION" >/dev/null 2>&1; then
    record "stepfunctions: Task com Lambda Java" "$OUTCOME_FAILS" "função ${PROBE_JAVA_FUNCTION} ausente; rode pnpm nx deploy access"
    return
  fi
  machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}lambda" --type STANDARD \
    --definition "$definition" --role-arn "$PROBE_ROLE_ARN" --query stateMachineArn --output text)
  execution=$(start_probe_execution "$machine" '{}')
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  if [[ "$status" == "$STATUS_SUCCEEDED" ]] && same_json "$output" '{"statusCode":200}'; then
    record "stepfunctions: Task com Lambda Java" "$OUTCOME_EXECUTES" "${PROBE_JAVA_FUNCTION} respondeu ${output}"
  else
    record "stepfunctions: Task com Lambda Java" "$OUTCOME_FAILS" "fim ${status}, saída ${output}"
  fi
}

probe_stepfunctions_nested() {
  local child parent definition execution status output child_status elapsed
  child=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}child" --type STANDARD \
    --definition "$CHILD_DEFINITION" --role-arn "$PROBE_ROLE_ARN" --query stateMachineArn --output text)
  definition=$(jq -nc --arg child "$child" '{
    StartAt: "Child",
    States: {
      Child: {
        Type: "Task", Resource: "arn:aws:states:::states:startExecution.sync:2", Next: "After",
        Parameters: {StateMachineArn: $child, Input: {}},
        ResultSelector: {"childStatus.$": "$.Status", "childOutput.$": "$.Output"}
      },
      After: {Type: "Pass", End: true}
    }
  }')
  parent=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}parent" --type STANDARD \
    --definition "$definition" --role-arn "$PROBE_ROLE_ARN" --query stateMachineArn --output text)
  execution=$(start_probe_execution "$parent" '{}')
  status=$(wait_execution_end "$execution")
  output=$(execution_field "$execution" output)
  elapsed=$(execution_duration_ms "$execution")
  child_status=$(awsl stepfunctions list-executions --state-machine-arn "$child" \
    --query 'executions[0].status' --output text)
  if [[ "$status" == "$STATUS_SUCCEEDED" && "$child_status" == "$STATUS_SUCCEEDED" ]] && ((elapsed >= CHILD_MIN_MS)) &&
    same_json "$output" '{"childStatus":"SUCCEEDED","childOutput":{"child":"done"}}'; then
    record "stepfunctions: filha com .sync:2" "$OUTCOME_EXECUTES" "a mãe esperou a filha (${elapsed} ms): ${output}"
  else
    record "stepfunctions: filha com .sync:2" "$OUTCOME_FAILS" "mãe ${status} em ${elapsed} ms, filha ${child_status}, saída ${output}"
  fi
}

dynamodb_key() {
  local pk="$1"
  jq -nc --arg pk "${pk}" '{pk: {S: $pk}}'
}

check_transaction_cancelled() {
  local items answer stored
  items=$(jq -nc --arg table "$STREAM_TABLE" '[
    {Put: {TableName: $table, Item: {pk: {S: "tx-written"}, status: {S: "new"}}}},
    {ConditionCheck: {TableName: $table, Key: {pk: {S: "tx-missing"}},
      ConditionExpression: "attribute_exists(pk)"}}
  ]')
  if answer=$(awsl dynamodb transact-write-items --transact-items "$items" 2>&1); then
    record "dynamodb: transação com condição falha" "$OUTCOME_FAILS" "a transação foi aceita"
    return
  fi
  stored=$(awsl dynamodb get-item --table-name "$STREAM_TABLE" --key "$(dynamodb_key tx-written)" \
    --query 'Item.pk.S' --output text)
  if [[ "$answer" == *TransactionCanceledException* && "$answer" == *"None, ConditionalCheckFailed"* && "$stored" == "None" ]]; then
    record "dynamodb: transação com condição falha" "$OUTCOME_EXECUTES" "cancelada inteira, motivos [None, ConditionalCheckFailed], nada gravado"
  else
    record "dynamodb: transação com condição falha" "$OUTCOME_FAILS" "gravado: ${stored}; resposta: ${answer}"
  fi
}

package_recorder() {
  mkdir -p "${PROBE_WORK_DIR}/recorder"
  cp "${SCRIPT_DIR}/probe-lambda-bootstrap.sh" "${PROBE_WORK_DIR}/recorder/bootstrap"
  chmod 755 "${PROBE_WORK_DIR}/recorder/bootstrap"
  (cd "${PROBE_WORK_DIR}/recorder" && zip -q -X ../recorder.zip bootstrap)
  echo "${PROBE_WORK_DIR}/recorder.zip"
}

# Cria uma Lambda com o runtime da sonda; "mode" vira a variável PROBE_MODE.
create_probe_function() {
  local function_name="$1" mode="$2" package
  package=$(package_recorder)
  awsl lambda create-function --function-name "$function_name" --runtime provided.al2023 \
    --handler bootstrap --role "$PROBE_ROLE_ARN" --zip-file "fileb://${package}" \
    --environment "Variables={PROBE_MODE=${mode}}" --query FunctionArn --output text >/dev/null
  awsl lambda wait function-active-v2 --function-name "$function_name"
}

create_recorder_function() {
  create_probe_function "$RECORDER_FUNCTION" recorder
}

recorded_events() {
  awsl logs filter-log-events --log-group-name "$RECORDER_LOG_GROUP" \
    --filter-pattern PROBE_EVENT --query 'events[].message' --output json 2>/dev/null |
    jq -r '.[]? | sub("^.*PROBE_EVENT "; "")' || true
}

# Espera o registro MODIFY do item "stream-item" chegar à Lambda e devolve-o.
wait_modify_record() {
  local deadline=$((SECONDS + STREAM_WAIT_SECONDS)) record_json
  while ((SECONDS < deadline)); do
    record_json=$(recorded_events | jq -c 'select(.Records?) | .Records[]
      | select(.eventName == "MODIFY" and .dynamodb.Keys.pk.S == "stream-item")' 2>/dev/null | head -1)
    if [[ -n "$record_json" ]]; then
      echo "$record_json"
      return
    fi
    sleep 2
  done
}

check_stream_reaches_lambda() {
  local stream_arn started record_json elapsed old_status new_status
  stream_arn=$(awsl dynamodb describe-table --table-name "$STREAM_TABLE" \
    --query Table.LatestStreamArn --output text)
  create_recorder_function
  awsl lambda create-event-source-mapping --function-name "$RECORDER_FUNCTION" \
    --event-source-arn "$stream_arn" --starting-position LATEST --batch-size 1 >/dev/null
  awsl dynamodb put-item --table-name "$STREAM_TABLE" \
    --item '{"pk":{"S":"stream-item"},"status":{"S":"old"}}' >/dev/null
  started=$SECONDS
  awsl dynamodb update-item --table-name "$STREAM_TABLE" --key "$(dynamodb_key stream-item)" \
    --update-expression 'SET #s = :new' --expression-attribute-names '{"#s":"status"}' \
    --expression-attribute-values '{":new":{"S":"new"}}' >/dev/null
  record_json=$(wait_modify_record)
  elapsed=$((SECONDS - started))
  old_status=$(jq -r '.dynamodb.OldImage.status.S // empty' <<<"${record_json:-$NO_EXTRA_STATES}")
  new_status=$(jq -r '.dynamodb.NewImage.status.S // empty' <<<"${record_json:-$NO_EXTRA_STATES}")
  if [[ "$old_status" == "old" && "$new_status" == "new" ]]; then
    record "dynamodb: stream aciona a Lambda" "$OUTCOME_EXECUTES" "MODIFY com OldImage e NewImage em cerca de ${elapsed} s"
  else
    record "dynamodb: stream aciona a Lambda" "$OUTCOME_FAILS" "sem registro MODIFY com as duas imagens em ${STREAM_WAIT_SECONDS} s"
  fi
}

check_ttl_behaviour() {
  local expired=$(($(date +%s) - 60)) deadline stored="presente"
  if ! awsl dynamodb update-time-to-live --table-name "$STREAM_TABLE" \
    --time-to-live-specification 'Enabled=true,AttributeName=expiresAt' >/dev/null 2>&1; then
    record "dynamodb: TTL" "$OUTCOME_FAILS" "UpdateTimeToLive recusado"
    return
  fi
  awsl dynamodb put-item --table-name "$STREAM_TABLE" \
    --item "{\"pk\":{\"S\":\"ttl-item\"},\"expiresAt\":{\"N\":\"${expired}\"}}" >/dev/null
  deadline=$((SECONDS + TTL_WAIT_SECONDS))
  while ((SECONDS < deadline)); do
    stored=$(awsl dynamodb get-item --table-name "$STREAM_TABLE" --key "$(dynamodb_key ttl-item)" \
      --query 'Item.pk.S' --output text)
    [[ "$stored" == "None" ]] && break
    sleep 1
  done
  if [[ "$stored" == "None" ]]; then
    record "dynamodb: TTL" "$OUTCOME_EXECUTES" "item vencido apagado em menos de ${TTL_WAIT_SECONDS} s"
  else
    record "dynamodb: TTL" "$OUTCOME_RESPONDS" "TTL ligado, item vencido ainda presente depois de ${TTL_WAIT_SECONDS} s"
  fi
}

probe_dynamodb() {
  local answer
  if ! answer=$(awsl dynamodb create-table --table-name "$STREAM_TABLE" \
    --attribute-definitions AttributeName=pk,AttributeType=S \
    --key-schema AttributeName=pk,KeyType=HASH --billing-mode PAY_PER_REQUEST \
    --stream-specification StreamEnabled=true,StreamViewType=NEW_AND_OLD_IMAGES 2>&1); then
    record "dynamodb: tabela com stream" "$OUTCOME_FAILS" "$answer"
    return
  fi
  awsl dynamodb wait table-exists --table-name "$STREAM_TABLE"
  check_transaction_cancelled
  check_stream_reaches_lambda
  check_ttl_behaviour
}

queue_arn() {
  local queue_url="$1"
  awsl sqs get-queue-attributes --queue-url "${queue_url}" --attribute-names QueueArn \
    --query Attributes.QueueArn --output text
}

# Lê a fila por alguns segundos e devolve o corpo de cada mensagem, uma por linha.
drain_queue_bodies() {
  local queue_url="$1" seconds="$2" deadline messages
  deadline=$((SECONDS + seconds))
  while ((SECONDS < deadline)); do
    messages=$(awsl sqs receive-message --queue-url "$queue_url" --max-number-of-messages 10 \
      --wait-time-seconds 2 --output json)
    jq -c '.Messages[]?.Body | fromjson' <<<"$messages" 2>/dev/null || true
    delete_received_messages "$queue_url" "$messages"
  done
}

check_rule_filters_detail_type() {
  local queue_url bodies matched other entries
  queue_url=$(awsl sqs create-queue --queue-name "${PROBE_PREFIX}events" --query QueueUrl --output text)
  awsl events create-event-bus --name "$EVENT_BUS" >/dev/null
  awsl events put-rule --name "${PROBE_PREFIX}match" --event-bus-name "$EVENT_BUS" \
    --event-pattern '{"detail-type":["probe.match"]}' >/dev/null
  awsl events put-targets --rule "${PROBE_PREFIX}match" --event-bus-name "$EVENT_BUS" \
    --targets "Id=queue,Arn=$(queue_arn "$queue_url")" >/dev/null
  entries=$(jq -nc --arg bus "$EVENT_BUS" '[
    {EventBusName: $bus, Source: "probe", DetailType: "probe.match", Detail: "{\"n\":1}"},
    {EventBusName: $bus, Source: "probe", DetailType: "probe.other", Detail: "{\"n\":2}"}
  ]')
  awsl events put-events --entries "$entries" >/dev/null
  bodies=$(drain_queue_bodies "$queue_url" 8)
  matched=$(jq -s '[.[] | select(."detail-type" == "probe.match")] | length' <<<"$bodies")
  other=$(jq -s '[.[] | select(."detail-type" != "probe.match")] | length' <<<"$bodies")
  if ((matched == 1 && other == 0)); then
    record "eventbridge: regra por detail-type" "$OUTCOME_EXECUTES" "só o probe.match chegou à fila"
  else
    record "eventbridge: regra por detail-type" "$OUTCOME_FAILS" "${matched} probe.match e ${other} outros na fila"
  fi
}

check_native_execution_event() {
  local queue_url machine bodies arrived
  queue_url=$(awsl sqs create-queue --queue-name "${PROBE_PREFIX}sfn-events" --query QueueUrl --output text)
  awsl events put-rule --name "${PROBE_PREFIX}sfn-status" \
    --event-pattern '{"source":["aws.states"],"detail-type":["Step Functions Execution Status Change"]}' >/dev/null
  awsl events put-targets --rule "${PROBE_PREFIX}sfn-status" \
    --targets "Id=queue,Arn=$(queue_arn "$queue_url")" >/dev/null
  machine=$(awsl stepfunctions create-state-machine --name "${PROBE_PREFIX}native-event" --type STANDARD \
    --definition '{"StartAt":"Done","States":{"Done":{"Type":"Pass","End":true}}}' \
    --role-arn "$PROBE_ROLE_ARN" --query stateMachineArn --output text)
  wait_execution_end "$(start_probe_execution "$machine" '{}')" >/dev/null
  bodies=$(drain_queue_bodies "$queue_url" "$NATIVE_EVENT_WAIT_SECONDS")
  arrived=$(jq -rs --arg m "$machine" '[.[] | select(.detail.stateMachineArn == $m) | .detail.status] | join(", ")' <<<"$bodies")
  if [[ -n "$arrived" ]]; then
    record "eventbridge: evento nativo do Step Functions" "$OUTCOME_EXECUTES" "presente no barramento padrão: ${arrived}"
  else
    record "eventbridge: evento nativo do Step Functions" "$OUTCOME_RESPONDS" "ausente: nenhum evento em ${NATIVE_EVENT_WAIT_SECONDS} s"
  fi
}

count_schedule_firings() {
  local source="$1"
  recorded_events | jq -r --arg source "$source" 'select(.probe? == $source) | .probe' 2>/dev/null |
    grep -c . || true
}

# A regra com ScheduleExpression no barramento padrão é o que o evento "schedule" do Serverless gera.
create_schedule_rule() {
  local function_arn="$1" targets
  targets=$(jq -nc --arg arn "$function_arn" '[{Id: "recorder", Arn: $arn, Input: ({probe: "rule-schedule"} | tojson)}]')
  awsl events put-rule --name "$SCHEDULE_RULE_NAME" --schedule-expression 'rate(1 minute)' >/dev/null
  awsl events put-targets --rule "$SCHEDULE_RULE_NAME" --targets "$targets" >/dev/null
}

record_firings() {
  local check="$1" firings="$2" elapsed="$3"
  if ((firings >= SCHEDULE_MIN_FIRINGS)); then
    record "$check" "$OUTCOME_EXECUTES" "${firings} disparos em ${elapsed} s"
  else
    record "$check" "$OUTCOME_FAILS" "${firings} disparo(s) em ${SCHEDULE_WAIT_SECONDS} s"
  fi
}

check_schedule_fires_lambda() {
  local function_arn deadline firings=0 rule_firings=0 started
  if ! function_arn=$(awsl lambda get-function --function-name "$RECORDER_FUNCTION" \
    --query Configuration.FunctionArn --output text 2>&1); then
    record "scheduler: rate(1 minute) na Lambda" "$OUTCOME_FAILS" "a Lambda ${RECORDER_FUNCTION} do DynamoDB não existe"
    record "eventbridge: regra rate(1 minute) na Lambda" "$OUTCOME_FAILS" "a Lambda ${RECORDER_FUNCTION} do DynamoDB não existe"
    return
  fi
  create_schedule_rule "$function_arn"
  awsl scheduler create-schedule --name "$SCHEDULE_NAME" --schedule-expression 'rate(1 minute)' \
    --flexible-time-window Mode=OFF \
    --target "{\"Arn\":\"${function_arn}\",\"RoleArn\":\"${PROBE_ROLE_ARN}\",\"Input\":\"{\\\"probe\\\":\\\"schedule\\\"}\"}" >/dev/null
  started=$SECONDS
  deadline=$((SECONDS + SCHEDULE_WAIT_SECONDS))
  while ((SECONDS < deadline)) && ((firings < SCHEDULE_MIN_FIRINGS || rule_firings < SCHEDULE_MIN_FIRINGS)); do
    sleep 10
    firings=$(count_schedule_firings schedule)
    rule_firings=$(count_schedule_firings rule-schedule)
  done
  record_firings "scheduler: rate(1 minute) na Lambda" "$firings" "$((SECONDS - started))"
  record_firings "eventbridge: regra rate(1 minute) na Lambda" "$rule_firings" "$((SECONDS - started))"
}

probe_eventbridge_and_scheduler() {
  check_rule_filters_detail_type
  check_native_execution_event
  check_schedule_fires_lambda
}

websocket_url() {
  local api_id="$1" ticket="$2"
  echo "ws://${AWS_ENDPOINT_URL#http://}/ws/${api_id}/${WEBSOCKET_STAGE}?ticket=${ticket}"
}

run_websocket_client() {
  local url="$1" wait_ms="$2"
  node "${SCRIPT_DIR}/probe-websocket-client.mjs" "${url}" "${wait_ms}"
}

# Espera o evento do tipo pedido (CONNECT, DISCONNECT) dessa API no log da
# Lambda e devolve o connectionId; vazio se não chegar.
wait_websocket_event() {
  local api_id="$1" event_type="$2" connection_id="${3:-}" deadline found
  deadline=$((SECONDS + WEBSOCKET_EVENT_WAIT_SECONDS))
  while ((SECONDS < deadline)); do
    found=$(recorded_events | jq -r --arg api "$api_id" --arg type "$event_type" --arg id "$connection_id" '
      select(.requestContext.apiId? == $api and .requestContext.eventType == $type)
      | select($id == "" or .requestContext.connectionId == $id)
      | .requestContext.connectionId' 2>/dev/null | head -1)
    if [[ -n "$found" ]]; then
      echo "$found"
      return
    fi
    sleep 1
  done
}

# WHY: $connect, $disconnect, $default e $request.body.action são nomes do API
# Gateway, e não variáveis do shell.
# shellcheck disable=SC2016
create_websocket_api() {
  local recorder_arn="$1" authorizer_arn="$2" api_id integration authorizer route
  api_id=$(awsl apigatewayv2 create-api --name "${PROBE_PREFIX}ws" --protocol-type WEBSOCKET \
    --route-selection-expression '$request.body.action' --query ApiId --output text)
  integration=$(awsl apigatewayv2 create-integration --api-id "$api_id" --integration-type AWS_PROXY \
    --integration-uri "$recorder_arn" --query IntegrationId --output text)
  authorizer=$(awsl apigatewayv2 create-authorizer --api-id "$api_id" --name "${PROBE_PREFIX}ticket" \
    --authorizer-type REQUEST --identity-source route.request.querystring.ticket \
    --authorizer-uri "arn:aws:apigateway:${AWS_REGION}:lambda:path/2015-03-31/functions/${authorizer_arn}/invocations" \
    --query AuthorizerId --output text)
  awsl apigatewayv2 create-route --api-id "$api_id" --route-key '$connect' --authorization-type CUSTOM \
    --authorizer-id "$authorizer" --target "integrations/${integration}" >/dev/null
  for route in '$disconnect' '$default'; do
    awsl apigatewayv2 create-route --api-id "$api_id" --route-key "$route" \
      --target "integrations/${integration}" >/dev/null
  done
  awsl apigatewayv2 create-stage --api-id "$api_id" --stage-name "$WEBSOCKET_STAGE" >/dev/null
  awsl apigatewayv2 create-deployment --api-id "$api_id" --stage-name "$WEBSOCKET_STAGE" >/dev/null
  echo "$api_id"
}

check_websocket_rejects_wrong_ticket() {
  local api_id="$1" result
  result=$(run_websocket_client "$(websocket_url "$api_id" wrong)" 3000)
  if [[ "$(jq -r '.opened' <<<"$result")" == "false" ]]; then
    record "apigateway: WebSocket sem bilhete válido" "$OUTCOME_EXECUTES" "conexão recusada: ${result}"
  else
    record "apigateway: WebSocket sem bilhete válido" "$OUTCOME_FAILS" "conectou: ${result}"
  fi
}

check_websocket_round_trip() {
  local api_id="$1" output="${PROBE_WORK_DIR}/websocket-client.json" client connection result disconnected
  mkdir -p "$PROBE_WORK_DIR"
  run_websocket_client "$(websocket_url "$api_id" probe-ok)" "$WEBSOCKET_CLIENT_MS" >"$output" &
  client=$!
  connection=$(wait_websocket_event "$api_id" CONNECT)
  if [[ -n "$connection" ]]; then
    awsl apigatewaymanagementapi post-to-connection --cli-binary-format raw-in-base64-out \
      --endpoint-url "${AWS_ENDPOINT_URL}/execute-api/${api_id}/${WEBSOCKET_STAGE}" \
      --connection-id "$connection" --data "$WEBSOCKET_PUSH" >/dev/null
  fi
  wait "$client" || true
  result=$(cat "$output")
  if [[ -n "$connection" && "$(jq -r '.opened' <<<"$result")" == "true" ]]; then
    record "apigateway: WebSocket com bilhete" "$OUTCOME_EXECUTES" "conectou; \$connect com o authorizer, conexão ${connection}"
  else
    record "apigateway: WebSocket com bilhete" "$OUTCOME_FAILS" "conexão ${connection:-sem \$connect}, cliente ${result}"
    return
  fi
  if [[ "$(jq -r --arg m "$WEBSOCKET_PUSH" '.messages | index($m) != null' <<<"$result")" == "true" ]]; then
    record "apigateway: PostToConnection" "$OUTCOME_EXECUTES" "o cliente recebeu ${WEBSOCKET_PUSH}"
  else
    record "apigateway: PostToConnection" "$OUTCOME_FAILS" "mensagens: $(jq -c '.messages' <<<"$result")"
  fi
  disconnected=$(wait_websocket_event "$api_id" DISCONNECT "$connection")
  if [[ -n "$disconnected" ]]; then
    record "apigateway: \$disconnect ao fechar" "$OUTCOME_EXECUTES" "chamado para ${disconnected}"
  else
    record "apigateway: \$disconnect ao fechar" "$OUTCOME_FAILS" "nenhum \$disconnect em ${WEBSOCKET_EVENT_WAIT_SECONDS} s"
  fi
}

probe_websocket() {
  local recorder_arn authorizer_arn api_id
  if ! recorder_arn=$(awsl lambda get-function --function-name "$RECORDER_FUNCTION" \
    --query Configuration.FunctionArn --output text 2>&1); then
    record "apigateway: WebSocket com bilhete" "$OUTCOME_FAILS" "a Lambda ${RECORDER_FUNCTION} do DynamoDB não existe"
    return
  fi
  create_probe_function "$AUTHORIZER_FUNCTION" authorizer
  authorizer_arn=$(awsl lambda get-function --function-name "$AUTHORIZER_FUNCTION" \
    --query Configuration.FunctionArn --output text)
  api_id=$(create_websocket_api "$recorder_arn" "$authorizer_arn")
  check_websocket_rejects_wrong_ticket "$api_id"
  check_websocket_round_trip "$api_id"
}

probe_secrets() {
  local stored
  if ! awsl secretsmanager create-secret --name "$SECRET_NAME" --secret-string "$SECRET_VALUE" >/dev/null 2>&1 ||
    ! stored=$(awsl secretsmanager get-secret-value --secret-id "$SECRET_NAME" \
      --query SecretString --output text 2>&1); then
    record "secretsmanager: criar e ler" "$OUTCOME_FAILS" "${stored:-CreateSecret recusado}"
    return
  fi
  if same_json "$stored" "$SECRET_VALUE"; then
    record "secretsmanager: criar e ler" "$OUTCOME_EXECUTES" "GetSecretValue devolve o valor gravado"
  else
    record "secretsmanager: criar e ler" "$OUTCOME_FAILS" "valor diferente do gravado"
  fi
}

first_subnet() {
  awsl ec2 describe-subnets --query 'Subnets[0].SubnetId' --output text
}

register_floci_reach_task() {
  local container
  container=$(jq -nc --arg image "$ECS_TASK_IMAGE" '[{
    name: "probe", image: $image, essential: true,
    command: ["--endpoint-url", "http://floci:4566", "sts", "get-caller-identity"],
    environment: [
      {name: "AWS_ACCESS_KEY_ID", value: "test"},
      {name: "AWS_SECRET_ACCESS_KEY", value: "test"},
      {name: "AWS_REGION", value: "us-east-1"}
    ]
  }]')
  awsl ecs register-task-definition --family "$ECS_TASK_FAMILY" --requires-compatibilities FARGATE \
    --network-mode awsvpc --cpu 256 --memory 512 --container-definitions "$container" >/dev/null
}

# Devolve "status<TAB>código de saída" da task; RUNNING se o limite de espera acabar antes.
wait_task_stopped() {
  local task_arn="$1" deadline state
  deadline=$((SECONDS + ECS_TASK_WAIT_SECONDS))
  while ((SECONDS < deadline)); do
    state=$(awsl ecs describe-tasks --cluster "$ECS_CLUSTER" --tasks "$task_arn" \
      --query 'tasks[0].[lastStatus, containers[0].exitCode]' --output text)
    [[ "$state" == STOPPED* ]] && break
    sleep 5
  done
  echo "$state"
}

# A task sem rota no ALB, na rede do Floci, alcança o próprio Floci: é o caminho do worker em container.
probe_ecs_task() {
  local subnet task_arn state
  awsl ecs create-cluster --cluster-name "$ECS_CLUSTER" >/dev/null
  register_floci_reach_task
  subnet=$(first_subnet)
  if ! task_arn=$(awsl ecs run-task --cluster "$ECS_CLUSTER" --task-definition "$ECS_TASK_FAMILY" \
    --launch-type FARGATE \
    --network-configuration "awsvpcConfiguration={subnets=[${subnet}],assignPublicIp=DISABLED}" \
    --query 'tasks[0].taskArn' --output text 2>&1); then
    record "ecs: task sem ALB alcança o Floci" "$OUTCOME_FAILS" "RunTask recusado: ${task_arn}"
    return
  fi
  state=$(wait_task_stopped "$task_arn")
  if [[ "$state" == $'STOPPED\t0' ]]; then
    record "ecs: task sem ALB alcança o Floci" "$OUTCOME_EXECUTES" "container saiu com 0 depois do sts na rede do Floci"
  else
    record "ecs: task sem ALB alcança o Floci" "$OUTCOME_FAILS" "estado final: ${state//$'\t'/ }"
  fi
}

print_summary() {
  echo "=== sonda concluída: ${#RESULTS[@]} verificação(ões), ${FAILURES} falha(s) ==="
}

main() {
  require_local_endpoint
  require_floci_up
  trap delete_probe_resources EXIT
  echo "=== sonda do Floci em ${AWS_ENDPOINT_URL} ==="
  delete_probe_resources
  probe_create_state_machine
  probe_create_queue
  probe_create_table
  probe_stepfunctions_primitives
  probe_stepfunctions_callback
  probe_stepfunctions_parallel
  probe_stepfunctions_map
  probe_stepfunctions_versions
  probe_stepfunctions_lambda
  probe_stepfunctions_nested
  probe_dynamodb
  probe_eventbridge_and_scheduler
  probe_websocket
  probe_secrets
  probe_ecs_task
  probe_cleanup_leaves_nothing
  print_summary
  [[ "$FAILURES" -eq 0 ]]
}

main "$@"

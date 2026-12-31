#!/usr/bin/env bash
# Prova do worker (README do worker): publica, num workspace descartável, a
# versão 1 de um processo (duas etapas, a segunda com um marco) e a 2
# desativada, a versão 1 de um processo de prazo curto (uma tarefa humana
# que vence em 1 min) e a versão 1 de um processo com um "para cada" de teto 2
# sobre a lista de uma etapa, roda o flociTest do run-worker (só os testes de
# PROVE_TESTS, quando a variável existe, no formato do --tests do Gradle) e,
# na saída, apaga o que criou direto nas tabelas e no bucket, porque os
# serviços não excluem dado.
# Rode pela trava e pelo heavy-run: o flociTest compila e sobe o Quarkus.
set -euo pipefail
repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
run_id="$(date +%s).$$"
readonly run_id
readonly email="run-prove.${run_id}@example.com"
readonly password='Prova-Senha-12345'
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly first_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"task-1","type":"task","position":{"x":0,"y":120},"data":{"label":"Triagem"}},
{"id":"task-2","type":"task","position":{"x":0,"y":200},"data":{"label":"Conferência","milestone":"Em conferência"}},
{"id":"end","type":"end","position":{"x":40,"y":280},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-task-1","source":"start","target":"task-1","sourceHandle":"out","targetHandle":"in"},
{"id":"task-1-task-2","source":"task-1","target":"task-2","sourceHandle":"out","targetHandle":"in"},
{"id":"task-2-end","source":"task-2","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly second_document="${first_document/Triagem/Análise}"
readonly expiry_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"check","type":"human-task","position":{"x":0,"y":120},"data":{"label":"Conferir","role":"Prova","dueIn":{"amount":1,"unit":"minutes"}}},
{"id":"late","type":"task","position":{"x":200,"y":200},"data":{"label":"Tratar o atraso"}},
{"id":"end","type":"end","position":{"x":40,"y":280},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-check","source":"start","target":"check","sourceHandle":"out","targetHandle":"in"},
{"id":"check-end","source":"check","target":"end","sourceHandle":"out","targetHandle":"in"},
{"id":"check-late","source":"check","target":"late","sourceHandle":"expired","targetHandle":"in"},
{"id":"late-end","source":"late","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly for_each_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"pedido","type":"task","position":{"x":0,"y":120},"data":{"label":"Pedido","fields":[{"id":"f-itens","label":"Itens","type":"list","itemType":"text","required":true}]}},
{"id":"fe","type":"for-each","position":{"x":0,"y":200},"data":{"label":"Cotar","source":"etapas.pedido.itens","maxConcurrency":2,"fields":[{"id":"f-nota","label":"Nota","type":"number"}]}},
{"id":"conferir","type":"task","position":{"x":0,"y":280},"data":{"label":"Conferir"}},
{"id":"end","type":"end","position":{"x":40,"y":360},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-pedido","source":"start","target":"pedido","sourceHandle":"out","targetHandle":"in"},
{"id":"pedido-fe","source":"pedido","target":"fe","sourceHandle":"out","targetHandle":"in"},
{"id":"fe-conferir","source":"fe","target":"conferir","sourceHandle":"out","targetHandle":"in"},
{"id":"conferir-end","source":"conferir","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

readonly signal_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"payment","type":"wait-event","position":{"x":0,"y":120},"data":{"label":"Aguardar o pagamento","eventName":"pagamento-confirmado"}},
{"id":"after","type":"task","position":{"x":0,"y":240},"data":{"label":"Depois do sinal"}},
{"id":"end","type":"end","position":{"x":40,"y":320},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-payment","source":"start","target":"payment","sourceHandle":"out","targetHandle":"in"},
{"id":"payment-after","source":"payment","target":"after","sourceHandle":"received","targetHandle":"in"},
{"id":"after-end","source":"after","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly pair_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"split","type":"parallel-split","position":{"x":40,"y":100},"data":{"label":"Em paralelo","branches":[{"id":"a","label":"Ramo A"},{"id":"b","label":"Ramo B"}]}},
{"id":"wait-a","type":"wait-event","position":{"x":0,"y":200},"data":{"label":"Aguardar o pagamento (A)","eventName":"pagamento-confirmado"}},
{"id":"wait-b","type":"wait-event","position":{"x":200,"y":200},"data":{"label":"Aguardar o pagamento (B)","eventName":"pagamento-confirmado"}},
{"id":"join","type":"parallel-join","position":{"x":40,"y":300},"data":{"label":"Juntar","pairId":"split"}},
{"id":"end","type":"end","position":{"x":40,"y":380},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-split","source":"start","target":"split","sourceHandle":"out","targetHandle":"in"},
{"id":"split-wait-a","source":"split","target":"wait-a","sourceHandle":"a","targetHandle":"in"},
{"id":"split-wait-b","source":"split","target":"wait-b","sourceHandle":"b","targetHandle":"in"},
{"id":"wait-a-join","source":"wait-a","target":"join","sourceHandle":"received","targetHandle":"in"},
{"id":"wait-b-join","source":"wait-b","target":"join","sourceHandle":"received","targetHandle":"in"},
{"id":"join-end","source":"join","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local contract_path="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${region}/${contract_path}" --query Parameter.Value --output text
}

fail() {
  printf 'FALHA  %s\n' "$1"
  exit 1
}

access_url="$(ssm_value access/api/base-url)"
process_url="$(ssm_value process/api/base-url)"
pool_id="$(ssm_value platform/cognito-user-pool/id)"
process_table="$(ssm_value process/table/name)"
bucket="$(ssm_value process/drafts-bucket/name)"
access_table="$(ssm_value access/table/name)"
run_table="$(ssm_value run/table/name)"
task_table="$(ssm_value task/table/name)"
run_url="$(ssm_value run/api/base-url)"
task_url="$(ssm_value task/api/base-url)"
readonly access_url process_url pool_id process_table bucket access_table run_table task_table run_url task_url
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

# WHY: cada gravação de revisão deixa um objeto no bucket, que pode ser versionado;
# só apagar cada versão e cada marcador de exclusão o esvazia.
delete_object_versions() {
  aws_local s3api list-object-versions --bucket "${bucket}" --prefix "${workspace_id}/" |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws_local s3api delete-object --bucket "${bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_workspace_items "${process_table}" || true
    delete_workspace_items "${run_table}" || true
    delete_workspace_items "${task_table}" || true
    delete_object_versions || true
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

# Faz o pedido, grava o corpo e imprime o status; a prova para se ele não for o esperado.
call() {
  local expected="$1" method="$2" url="$3"
  shift 3
  local status
  status="$(curl -sS -o "${body}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' \
    -H "Authorization: Bearer ${access_token}" "$@" "${url}")"
  [[ "${status}" == "${expected}" ]] || fail "${method} ${url}: esperado ${expected}, veio ${status}"
}

send_json() {
  local expected="$1" method="$2" url="$3" json="$4"
  shift 4
  call "${expected}" "${method}" "${url}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Prova run" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" |
  jq -r .access_token)"

call 200 GET "${access_url}/me"
person_id="$(jq -r .id "${body}")"
send_json 201 POST "${access_url}/workspaces" "{\"name\":\"Prova run ${run_id}\"}" -H "Idempotency-Key: prove-${run_id}-access-workspace"
workspace_id="$(jq -r .id "${body}")"
call 200 GET "${access_url}/workspaces/${workspace_id}"
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
send_json 200 PUT "${access_url}/workspaces/${workspace_id}/members/${person_id}" "{\"roles\":[\"${admin_role}\"]}" -H "Idempotency-Key: prove-${run_id}-access-member" -H 'If-Match: "0"'

readonly processes_url="${process_url}/v1/workspaces/${workspace_id}/processes"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${first_document}" '{name: "Prova do run", document: $document}')" \
  -H "Idempotency-Key: prove-${run_id}-process"
process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: prove-${run_id}-1" \
  -H "If-Match: \"${revision}\""
send_json 200 PUT "${processes_url}/${process_id}/draft" \
  "$(jq -cn --argjson document "${second_document}" '{document: $document}')" -H "If-Match: \"${revision}\"" \
  -H "Idempotency-Key: prove-${run_id}-draft"
revision="$(jq -r .revision.id "${body}")"
call 201 POST "${processes_url}/${process_id}/versions" -H "Idempotency-Key: prove-${run_id}-2" \
  -H "If-Match: \"${revision}\""
call 204 POST "${processes_url}/${process_id}/versions/2/deactivation" \
  -H "Idempotency-Key: prove-${run_id}-deactivation"
printf 'ok     workspace %s com a versão 1 ativa e a 2 desativada do processo %s\n' "${workspace_id}" "${process_id}"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${expiry_document}" '{name: "Prova do prazo", document: $document}')" \
  -H "Idempotency-Key: prove-${run_id}-process-expiry"
expiry_process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${expiry_process_id}/versions" -H "Idempotency-Key: prove-${run_id}-expiry" \
  -H "If-Match: \"${revision}\""
printf 'ok     versão 1 do processo de prazo curto %s\n' "${expiry_process_id}"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${for_each_document}" '{name: "Prova do para cada", document: $document}')" \
  -H "Idempotency-Key: prove-${run_id}-process-for-each"
for_each_process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${for_each_process_id}/versions" -H "Idempotency-Key: prove-${run_id}-for-each" \
  -H "If-Match: \"${revision}\""
printf 'ok     versão 1 do processo do para cada %s\n' "${for_each_process_id}"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${signal_document}" '{name: "Prova do sinal", document: $document}')" \
  -H "Idempotency-Key: prove-${run_id}-process-signal"
signal_process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${signal_process_id}/versions" -H "Idempotency-Key: prove-${run_id}-signal" \
  -H "If-Match: \"${revision}\""
printf 'ok     versão 1 do processo do sinal %s\n' "${signal_process_id}"
send_json 201 POST "${processes_url}" \
  "$(jq -cn --argjson document "${pair_document}" '{name: "Prova do sinal em paralelo", document: $document}')" \
  -H "Idempotency-Key: prove-${run_id}-process-pair"
pair_process_id="$(jq -r .id "${body}")"
revision="$(jq -r .draftRevision.id "${body}")"
call 201 POST "${processes_url}/${pair_process_id}/versions" -H "Idempotency-Key: prove-${run_id}-pair" \
  -H "If-Match: \"${revision}\""
printf 'ok     versão 1 do processo de dois sinais em paralelo %s\n' "${pair_process_id}"

floci_tests=(:run-worker:flociTest)
if [[ -n "${PROVE_TESTS:-}" ]]; then
  floci_tests+=(--tests "${PROVE_TESTS}")
fi

cd "${repo_root}"
PROVE_WORKSPACE_ID="${workspace_id}" PROVE_PROCESS_ID="${process_id}" \
  PROVE_EXPIRY_PROCESS_ID="${expiry_process_id}" \
  PROVE_FOR_EACH_PROCESS_ID="${for_each_process_id}" PROVE_ACCESS_TOKEN="${access_token}" \
  PROVE_SIGNAL_PROCESS_ID="${signal_process_id}" PROVE_PAIR_PROCESS_ID="${pair_process_id}" \
  TASK_TABLE_NAME="${task_table}" TASK_BASE_URL="${task_url}" RUN_BASE_URL="${run_url}" \
  RUN_TABLE_NAME="${run_table}" PROCESS_BASE_URL="${process_url}" \
  ACCESS_BASE_URL="${access_url}" \
  TEMPORAL_ADDRESS="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")" \
  TEMPORAL_NAMESPACE="$(ssm_value temporal/namespace/name)" \
  OAUTH_BASE_URL="$(ssm_value platform/cognito-user-pool/oauth-base-url)" \
  RUN_MACHINE_CLIENT_ID="$(ssm_value run/cognito-client/id)" \
  RUN_MACHINE_SECRET_ARN="$(ssm_value run/cognito-client/secret-arn)" \
  GRADLE_OPTS=-Dorg.gradle.daemon=false ./gradlew --no-daemon "${floci_tests[@]}"

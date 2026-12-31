#!/usr/bin/env bash
# Smoke test do board implantado no Floci depois do access e do board-consumer:
# com uma pessoa descartável que administra a plataforma e um workspace só do
# teste, percorre o que só o ambiente implantado prova (README do board, seção
# "Comandos"). Na saída, tira o anexo pela rota e apaga o resto direto nas
# tabelas e no bucket, porque nem o board nem o access excluem o que ele criou.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=board
run_id="$(date +%s).$$"
readonly run_id
readonly email="${service}-smoke.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
readonly parent_wait_seconds=30
# NOTE: o teto do anexo; no teto, o envio em base64 e a resposta binária são os
# maiores que o API Gateway e a Lambda levam neste serviço.
readonly attachment_bytes=512000
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly headers="${work_dir}/headers"
readonly upload="${work_dir}/upload.bin"
readonly upload_json="${work_dir}/upload.json"
readonly download="${work_dir}/download.bin"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local name="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${region}/${name}" --query Parameter.Value --output text
}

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

api_url="$(ssm_value "${service}/api/base-url" 2>/dev/null)" ||
  { fail "o ${service} não está implantado no Floci (pnpm nx deploy ${service})"; exit 1; }
readonly api_url
access_url="$(ssm_value access/api/base-url 2>/dev/null)" ||
  { fail "o access não está no ar no Floci (pnpm nx docker:run access)"; exit 1; }
readonly access_url
pool_id="$(ssm_value platform/cognito-user-pool/id)"
readonly pool_id
board_table="$(ssm_value board/table/name)"
readonly board_table
bucket="$(ssm_value board/attachments-bucket/name)"
readonly bucket
access_table="$(ssm_value access/table/name)"
readonly access_table
access_token=""
person_id=""
workspace_id=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_board_items() {
  aws_local dynamodb scan --table-name "${board_table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" | delete_items "${board_table}"
}

# WHY: o bucket é versionado; a remoção pela rota deixa a versão antiga e o
# marcador de exclusão, que só saem apagando cada versão.
delete_object_versions() {
  aws_local s3api list-object-versions --bucket "${bucket}" --prefix "${workspace_id}/" |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws_local s3api delete-object --bucket "${bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

delete_workspace() {
  aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" | delete_items "${access_table}"
}

delete_person() {
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}"
  aws_local dynamodb delete-item --table-name "${access_table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${person_id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_board_items || true
    delete_object_versions || true
    delete_workspace || true
  fi
  if [[ -n "${person_id}" && "${person_id}" != null ]]; then
    delete_person || true
  fi
}
trap cleanup EXIT

request() {
  local method="$1" url="$2"
  shift 2
  curl -sS -o "${body}" -D "${headers}" -w '%{http_code}' --max-time 60 -X "${method}" "$@" "${url}"
}

call_access() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${access_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_access_json() {
  local method="$1" path="$2" key="$3" json="$4"
  shift 4
  call_access "${method}" "${path}" -H "Idempotency-Key: smoke-${run_id}-access-${key}" \
    -H 'Content-Type: application/json' --data "${json}" "$@"
}

call_board() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${api_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

# NOTE: toda escrita do board exige a chave de idempotência; o nome dado a cada
# comando a torna única no teste e repetível de propósito.
send_board() {
  local method="$1" path="$2" key="$3"
  shift 3
  call_board "${method}" "${path}" -H "Idempotency-Key: smoke-${run_id}-${key}" "$@"
}

send_board_json() {
  local method="$1" path="$2" key="$3" json="$4"
  send_board "${method}" "${path}" "${key}" -H 'Content-Type: application/json' --data "${json}"
}

download_attachment() {
  curl -sS -o "${download}" -D "${headers}" -w '%{http_code}' --max-time 60 \
    -H "Authorization: Bearer ${access_token}" "${api_url}${cards_path}/${child_id}/attachments/${attachment_id}/content"
}

header_value() {
  local name="$1"
  grep -i "^${name}:" "${headers}" | head -n 1 | cut -d ' ' -f 2- | tr -d '\r' || true
}

sha256_of() {
  local file="$1"
  sha256sum "${file}" | cut -d ' ' -f 1
}

millis() {
  date +%s%3N
}

# NOTE: o board-consumer reage ao fato do movimento pelo stream da tabela, cerca
# de 1 s depois com a função quente; o primeiro lote depois do deploy soma o cold
# start dela.
wait_for_parent_in_done() {
  local deadline=$((SECONDS + parent_wait_seconds))
  parent_column=""
  while ((SECONDS < deadline)); do
    if [[ "$(call_board GET "${cards_path}/${parent_id}")" == 200 ]]; then
      parent_column="$(jq -r .columnId "${body}")"
    fi
    if [[ "${parent_column}" == "${done_column}" ]]; then
      return 0
    fi
    sleep 1
  done
}

# NOTE: o board grava a execução depois de aplicar as ações, e por isso o pai já
# pode estar na conclusão sem o registro.
wait_for_applied_execution() {
  local deadline=$((SECONDS + parent_wait_seconds))
  execution_applied=false
  while ((SECONDS < deadline)); do
    executions_status="$(call_board GET "${board_path}/automations/${automation_id}/executions")"
    if [[ "${executions_status}" == 200 ]]; then
      execution_applied="$(jq -r '[.items[] | select(.status == "RAN" and (.actions | map(.outcome) | index("APPLIED") != null))] | length >= 1' "${body}")"
    fi
    if [[ "${execution_applied}" == true ]]; then
      return 0
    fi
    sleep 1
  done
}

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke ${service}" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" | jq -r .access_token)"

expect "o health responde 200 sem token" "$(request GET "${api_url}/health")" 200
expect "sem token, a lista responde 401" "$(request GET "${api_url}/v1/workspaces/smoke/boards")" 401
expect "com token adulterado, a lista responde 401" \
  "$(request GET "${api_url}/v1/workspaces/smoke/boards" -H "Authorization: Bearer ${access_token}x")" 401

expect "o access registra a pessoa no /me" "$(call_access GET /me)" 200
person_id="$(jq -r .id "${body}")"
expect "o access cria o workspace do teste" \
  "$(send_access_json POST /workspaces workspace "{\"name\":\"Smoke board ${run_id}\"}")" 201
workspace_id="$(jq -r .id "${body}")"
readonly ws_path="/v1/workspaces/${workspace_id}"
readonly boards_path="${ws_path}/boards"
readonly cards_path="${ws_path}/cards"
expect "o access mostra o workspace com o papel inicial" "$(call_access GET "/workspaces/${workspace_id}")" 200
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
expect "a pessoa entra no workspace como membro" \
  "$(send_access_json PUT "/workspaces/${workspace_id}/members/${person_id}" member "{\"roles\":[\"${admin_role}\"]}" -H 'If-Match: "0"')" 200

expect "com as permissões lidas do access, a lista responde 200" "$(call_board GET "${boards_path}")" 200
expect "a lista do workspace novo vem vazia" "$(jq -c .items "${body}")" "[]"

expect "criar o quadro responde 201" "$(send_board_json POST "${boards_path}" board '{"name":"Quadro smoke"}')" 201
board_id="$(jq -r .id "${body}")"
expect "o quadro volta com o nome" "$(jq -r .name "${body}")" "Quadro smoke"
expect "o quadro volta com a revisão no ETag" "$(header_value etag)" "\"$(jq -r .revision "${body}")\""
expect "repetir a mesma chave responde 201" "$(send_board_json POST "${boards_path}" board '{"name":"Quadro smoke"}')" 201
expect "a repetição devolve o mesmo quadro" "$(jq -r .id "${body}")" "${board_id}"

readonly board_path="${boards_path}/${board_id}"
expect "acrescentar a coluna A fazer responde 201" \
  "$(send_board_json POST "${board_path}/columns" column-todo '{"name":"A fazer"}')" 201
todo_column="$(jq -r .id "${body}")"
expect "acrescentar a coluna Feito responde 201" \
  "$(send_board_json POST "${board_path}/columns" column-done '{"name":"Feito"}')" 201
done_column="$(jq -r .id "${body}")"
expect "escolher a coluna de conclusão responde 200" \
  "$(send_board_json PUT "${board_path}/done-column" done-column "{\"columnId\":\"${done_column}\"}")" 200
expect "o quadro guarda a coluna de conclusão" "$(jq -r .doneColumnId "${body}")" "${done_column}"
expect "o catálogo oferece o modelo que acompanha os filhos" \
  "$(call_board GET "${ws_path}/automation-templates")" 200
jq -c '.items[] | select(.key == "parentFollowsChildren") | .definition' "${body}" >"${work_dir}/model.json"
expect "criar a automação do modelo responde 201" \
  "$(send_board_json POST "${board_path}/automations" automation "$(<"${work_dir}/model.json")")" 201
automation_id="$(jq -r .id "${body}")"
expect "a automação volta ligada, com o gatilho de movimento" \
  "$(jq -r '.enabled and .trigger.type == "card.moved"' "${body}")" true
expect "ver o quadro responde 200" "$(call_board GET "${board_path}")" 200
expect "o quadro traz as duas colunas, na ordem" "$(jq -c '[.columns[].name]' "${body}")" '["A fazer","Feito"]'

expect "criar o cartão pai responde 201" \
  "$(send_board_json POST "${board_path}/cards" card-parent "{\"columnId\":\"${todo_column}\",\"title\":\"Pai\"}")" 201
parent_id="$(jq -r .id "${body}")"
expect "o cartão entra na coluna pedida" "$(jq -r .columnId "${body}")" "${todo_column}"
expect "o cartão ganha o código do quadro" "$(jq -r .code "${body}")" QD-1
expect "criar o cartão filho responde 201" \
  "$(send_board_json POST "${board_path}/cards" card-child \
    "{\"columnId\":\"${todo_column}\",\"title\":\"Filho\",\"parentId\":\"${parent_id}\"}")" 201
child_id="$(jq -r .id "${body}")"
expect "o filho guarda o pai" "$(jq -r .parentId "${body}")" "${parent_id}"

expect "pôr como responsável um membro, conferido no access, responde 200" \
  "$(send_board_json PUT "${cards_path}/${child_id}/assignee" assignee "{\"personId\":\"${person_id}\"}")" 200
expect "o cartão guarda o responsável" "$(jq -r .assigneeId "${body}")" "${person_id}"
expect "pôr como responsável quem não participa do workspace responde 400" \
  "$(send_board_json PUT "${cards_path}/${child_id}/assignee" assignee-outsider '{"personId":"smoke-nao-membro"}')" 400
expect "a recusa do responsável é entrada inválida" "$(jq -r .error.code "${body}")" invalid_input
expect "ver o cartão filho responde 200" "$(call_board GET "${cards_path}/${child_id}")" 200
expect "o cartão sem processo não tem espera por vaga" "$(jq -r .capacityWait "${body}")" null
expect "tentar de novo a espera de um cartão sem espera vencida responde 409" \
  "$(send_board POST "${cards_path}/${child_id}/capacity-retries" capacity-retry)" 409
expect "a recusa da nova tentativa é capacity_wait_not_expired" "$(jq -r .error.code "${body}")" \
  capacity_wait_not_expired

head -c "${attachment_bytes}" /dev/urandom >"${upload}"
jq -n --rawfile content <(base64 -w 0 "${upload}") \
  '{name: "smoke.bin", mediaType: "application/octet-stream", content: $content}' >"${upload_json}"
expect "anexar um arquivo binário responde 201" \
  "$(send_board POST "${cards_path}/${child_id}/attachments" attachment -H 'Content-Type: application/json' \
    --data-binary "@${upload_json}")" 201
attachment_id="$(jq -r .id "${body}")"
expect "o anexo guarda o tamanho decodificado" "$(jq -r .size "${body}")" "${attachment_bytes}"
expect "baixar o anexo responde 200" "$(download_attachment)" 200
expect "o anexo volta com os mesmos bytes" "$(sha256_of "${download}")" "$(sha256_of "${upload}")"
expect "o anexo volta como application/octet-stream" "$(header_value content-type)" application/octet-stream
expect "o anexo volta para baixar com o nome dele" "$(header_value content-disposition)" \
  "attachment; filename=\"smoke.bin\"; filename*=UTF-8''smoke.bin"
expect "o anexo volta com nosniff" "$(header_value x-content-type-options)" nosniff
expect "o anexo volta sem cache" "$(header_value cache-control)" no-store

expect "mover o filho para a conclusão responde 200" \
  "$(send_board_json POST "${cards_path}/${child_id}/moves" move-child "{\"columnId\":\"${done_column}\"}")" 200
expect "o filho fica na coluna de conclusão" "$(jq -r .columnId "${body}")" "${done_column}"
moved_at="$(millis)"
wait_for_parent_in_done
parent_wait_ms=$(($(millis) - moved_at))
expect "a automação do pai leva o pai para a conclusão (em ${parent_wait_ms} ms)" "${parent_column}" "${done_column}"
wait_for_applied_execution
expect "a execução da automação responde 200" "${executions_status}" 200
expect "a automação registra a execução com a ação aplicada" "${execution_applied}" true
expect "o histórico do pai responde 200" "$(call_board GET "${cards_path}/${parent_id}/activity")" 200
expect "o último registro do pai é o movimento" "$(jq -r '.items[0].type' "${body}")" card.moved.v1
expect "quem moveu o pai foi o sistema, pela automação" "$(jq -r '.items[0].actor' "${body}")" system
expect "a atividade do pai diz qual automação o moveu" "$(jq -r '.items[0].automation.id' "${body}")" "${automation_id}"

expect "tirar o anexo responde 204" \
  "$(send_board DELETE "${cards_path}/${child_id}/attachments/${attachment_id}" attachment-removal)" 204
expect "o anexo tirado não se baixa mais" "$(download_attachment)" 404

printf 'tempo  %s s\n' "${SECONDS}"
exit "${failed}"

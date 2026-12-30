#!/usr/bin/env bash
# Smoke test do process implantado no Floci depois do access: com uma pessoa
# descartável que administra a plataforma e um workspace só do teste, percorre
# as rotas do serviço e a recusa de quem não tem papel no workspace. Na saída,
# apaga as pessoas e, direto nas tabelas e no bucket, o que o teste criou,
# porque nem o process nem o access excluem o que ele criou.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=process
run_id="$(date +%s).$$"
readonly run_id
readonly email="${service}-smoke.${run_id}@example.com"
readonly outsider_email="${service}-smoke-outsider.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
readonly expected_node_types=25
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly headers="${work_dir}/headers"

readonly valid_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"start","type":"start","position":{"x":40,"y":0},"data":{"label":"Início","trigger":"manual"}},
{"id":"task-1","type":"task","position":{"x":0,"y":120},"data":{"label":"Primeira etapa","description":"Descreva a atividade."}},
{"id":"end","type":"end","position":{"x":40,"y":280},"data":{"label":"Fim","outcome":"completed"}}],"edges":[
{"id":"start-task-1","source":"start","target":"task-1","sourceHandle":"out","targetHandle":"in"},
{"id":"task-1-end","source":"task-1","target":"end","sourceHandle":"out","targetHandle":"in"}]}}'
readonly renamed_document="${valid_document/Primeira etapa/Triagem}"
readonly final_document="${valid_document/Primeira etapa/Análise}"
readonly broken_document='{"version":2,"lanes":[],"graph":{"nodes":[
{"id":"a","type":"task","position":{"x":0,"y":0},"data":{"label":"a"}}],"edges":[]}}'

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
process_table="$(ssm_value process/table/name)"
readonly process_table
bucket="$(ssm_value process/drafts-bucket/name)"
readonly bucket
access_table="$(ssm_value access/table/name)"
readonly access_table
access_token=""
outsider_token=""
person_id=""
outsider_id=""
workspace_id=""

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_process_items() {
  aws_local dynamodb scan --table-name "${process_table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" | delete_items "${process_table}"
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

delete_workspace() {
  aws_local dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' \
    --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" | delete_items "${access_table}"
}

delete_person() {
  local id="$1"
  aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
    --expression-attribute-values "{\":id\":{\"S\":\"${id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}"
  aws_local dynamodb delete-item --table-name "${access_table}" \
    --key "{\"pk\":{\"S\":\"PERSON#${id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null
}

cleanup() {
  local username
  for username in "${email}" "${outsider_email}"; do
    aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${username}" >/dev/null 2>&1 || true
  done
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_process_items || true
    delete_object_versions || true
    delete_workspace || true
  fi
  local id
  for id in "${person_id}" "${outsider_id}"; do
    if [[ -n "${id}" && "${id}" != null ]]; then
      delete_person "${id}" || true
    fi
  done
}
trap cleanup EXIT

request() {
  local method="$1" url="$2"
  shift 2
  curl -sS -o "${body}" -D "${headers}" -w '%{http_code}' --max-time 60 -X "${method}" -H 'Expect:' "$@" "${url}"
}

call_access() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${access_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_access_json() {
  local method="$1" path="$2" key="$3" json="$4"
  call_access "${method}" "${path}" -H "Idempotency-Key: smoke-${run_id}-access-${key}" \
    -H 'Content-Type: application/json' --data "${json}"
}

call_process() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${api_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_process_json() {
  local method="$1" path="$2" json="$3"
  shift 3
  call_process "${method}" "${path}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

call_outsider() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${api_url}${path}" -H "Authorization: Bearer ${outsider_token}" "$@"
}

send_outsider_json() {
  local method="$1" path="$2" json="$3"
  shift 3
  call_outsider "${method}" "${path}" -H 'Content-Type: application/json' --data "${json}" "$@"
}

header_value() {
  local name="$1"
  grep -i "^${name}:" "${headers}" | head -n 1 | cut -d ' ' -f 2- | tr -d '\r' || true
}

field() {
  local filter="$1"
  jq -r "${filter}" "${body}"
}

document_body() {
  local document="$1"
  jq -cn --argjson document "${document}" '{document: $document}'
}

create_body() {
  local name="$1" document="$2"
  jq -cn --arg name "${name}" --argjson document "${document}" '{name: $name, description: "Smoke test", document: $document}'
}

simulation_body() {
  local document="$1" answers="$2"
  jq -cn --argjson document "${document}" --argjson answers "${answers}" '{document: $document, input: {}, answers: $answers}'
}

create_person() {
  local username="$1"
  aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${username}" --message-action SUPPRESS \
    --user-attributes Name=email,Value="${username}" Name=email_verified,Value=true Name=name,Value="Smoke ${service}" >/dev/null
  aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${username}" \
    --password "${password}" --permanent
}

login() {
  local username="$1"
  bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${username}" "${password}" | jq -r .access_token
}

create_person "${email}"
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
access_token="$(login "${email}")"
create_person "${outsider_email}"
outsider_token="$(login "${outsider_email}")"

expect "o health responde 200 sem token" "$(request GET "${api_url}/health")" 200
expect "sem token, a lista responde 401" "$(request GET "${api_url}/v1/workspaces/smoke/processes")" 401
expect "com token adulterado, a lista responde 401" \
  "$(request GET "${api_url}/v1/workspaces/smoke/processes" -H "Authorization: Bearer ${access_token}x")" 401

expect "o access registra a pessoa no /me" "$(call_access GET /me)" 200
person_id="$(jq -r .id "${body}")"
expect "o access cria o workspace do teste" \
  "$(send_access_json POST /workspaces workspace "{\"name\":\"Smoke process ${run_id}\"}")" 201
workspace_id="$(jq -r .id "${body}")"
readonly processes_path="/v1/workspaces/${workspace_id}/processes"
expect "o access mostra o workspace com o papel inicial" "$(call_access GET "/workspaces/${workspace_id}")" 200
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
expect "a pessoa entra no workspace como membro" \
  "$(send_access_json PUT "/workspaces/${workspace_id}/members/${person_id}" member "{\"roles\":[\"${admin_role}\"]}")" 200

expect "com as permissões lidas do access, a lista responde 200" "$(call_process GET "${processes_path}")" 200
expect "a lista do workspace novo vem vazia" "$(jq -c .items "${body}")" "[]"
expect "o catálogo de nós responde 200" "$(call_process GET "/v1/workspaces/${workspace_id}/node-types")" 200
expect "o catálogo traz os ${expected_node_types} tipos de nó" "$(field '.items | length')" "${expected_node_types}"
expect "o catálogo traz o vencimento e a compensação da tarefa humana" \
  "$(field '[.items[] | select(.kind == "human-task") | .fields[].name] | contains(["onExpiry", "expiryAssignee", "compensation"])')" true
expect "o catálogo traz a propagação do cancelamento no subprocesso" \
  "$(field '[.items[] | select(.kind == "subprocess") | .fields[].name] | index("cancelPropagation") != null')" true

expect "criar o processo com o documento válido responde 201" \
  "$(send_process_json POST "${processes_path}" "$(create_body Admissão "${valid_document}")" \
    -H "Idempotency-Key: smoke-${run_id}-create")" 201
process_id="$(field .id)"
readonly process_id
readonly process_path="${processes_path}/${process_id}"
expect "o processo volta com o nome" "$(field .name)" Admissão
expect "o processo nasce com a revisão 1 do rascunho" "$(field .draftRevision.number)" 1
expect "o processo volta com a revisão da definição no ETag" "$(header_value etag)" "\"$(field .revision)\""
expect "o processo volta com o endereço no Location" "$(header_value location)" "${process_path}"
expect "repetir o nome responde 409" \
  "$(send_process_json POST "${processes_path}" "$(create_body admissão "${valid_document}")" \
    -H "Idempotency-Key: smoke-${run_id}-create-same-name")" 409
expect "o 409 diz que o nome já existe" "$(field .error.code)" name_taken
expect "criar o processo com o documento com problema responde 201" \
  "$(send_process_json POST "${processes_path}" "$(create_body Reembolso "${broken_document}")" \
    -H "Idempotency-Key: smoke-${run_id}-create-broken")" 201
broken_id="$(field .id)"
readonly broken_path="${processes_path}/${broken_id}"

expect "ver o processo responde 200" "$(call_process GET "${process_path}")" 200
expect "ver o processo traz o nome" "$(field .name)" Admissão
expect "ver o processo traz a descrição" "$(field .description)" "Smoke test"
expect "o processo ainda não tem versão" "$(field .lastVersion)" null
expect "listar os processos responde 200" "$(call_process GET "${processes_path}")" 200
expect "a lista traz os dois, por nome" "$(jq -c '[.items[].name]' "${body}")" '["Admissão","Reembolso"]'
expect "a lista de arquivados vem vazia" "$(call_process GET "${processes_path}?archived=true")" 200
expect "nenhum processo está arquivado" "$(jq -c .items "${body}")" "[]"

expect "ler o rascunho responde 200" "$(call_process GET "${process_path}/draft")" 200
first_revision="$(field .revision.id)"
readonly first_revision
expect "o rascunho está na revisão 1" "$(field .revision.number)" 1
expect "o rascunho volta com o id da revisão no ETag" "$(header_value etag)" "\"${first_revision}\""
expect "salvar o rascunho com If-Match responde 200" \
  "$(send_process_json PUT "${process_path}/draft" "$(document_body "${renamed_document}")" -H "If-Match: \"${first_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-draft")" 200
second_revision="$(field .revision.id)"
readonly second_revision
expect "o rascunho salvo está na revisão 2" "$(field .revision.number)" 2
expect "salvar com a revisão velha responde 412" \
  "$(send_process_json PUT "${process_path}/draft" "$(document_body "${valid_document}")" -H "If-Match: \"${first_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-draft-stale")" 412
expect "o 412 diz que a precondição falhou" "$(field .error.code)" precondition_failed
expect "salvar sem If-Match responde 428" \
  "$(send_process_json PUT "${process_path}/draft" "$(document_body "${valid_document}")" \
    -H "Idempotency-Key: smoke-${run_id}-draft-unconditional")" 428
expect "o 428 diz que a precondição é obrigatória" "$(field .error.code)" precondition_required
expect "ler o rascunho depois traz a revisão 2" "$(call_process GET "${process_path}/draft")" 200
expect "o rascunho guarda o documento salvo" "$(field '.document.graph.nodes[] | select(.id == "task-1") | .data.label')" Triagem
expect "o histórico de revisões responde 200" "$(call_process GET "${process_path}/draft/revisions")" 200
expect "o histórico traz as duas revisões" "$(field '.items | length')" 2

expect "validar o documento sem problema responde 200" \
  "$(send_process_json POST "${process_path}/validations" "$(document_body "${renamed_document}")")" 200
expect "o documento sem problema não tem erro" "$(field '[.issues[] | select(.severity == "error")] | length')" 0
expect "validar o documento com problema responde 200" \
  "$(send_process_json POST "${broken_path}/validations" "$(document_body "${broken_document}")")" 200
expect "o documento com problema traz erro" "$(field '[.issues[] | select(.severity == "error")] | length > 0')" true

expect "simular o primeiro pedido responde 200" \
  "$(send_process_json POST "${process_path}/simulations" "$(simulation_body "${renamed_document}" '[]')")" 200
expect "o processo para na tarefa que pede uma pessoa" "$(field .status)" running
expect "a etapa aberta é a tarefa" "$(field '.open[0].step')" task-1
answers='[{"type":"complete","step":"task-1","values":{},"note":"ok"}]'
expect "simular com a resposta que conclui a tarefa responde 200" \
  "$(send_process_json POST "${process_path}/simulations" "$(simulation_body "${renamed_document}" "${answers}")")" 200
expect "o processo termina concluído" "$(field .status)" completed
expect "a resposta foi aplicada" "$(field .applied)" 1

expect "publicar sem Idempotency-Key responde 400" \
  "$(call_process POST "${process_path}/versions" -H "If-Match: \"${second_revision}\"")" 400
expect "publicar sem If-Match responde 428" \
  "$(call_process POST "${process_path}/versions" -H "Idempotency-Key: smoke-${run_id}-publish")" 428
expect "publicar com Idempotency-Key e If-Match responde 201" \
  "$(call_process POST "${process_path}/versions" -H "Idempotency-Key: smoke-${run_id}-publish" -H "If-Match: \"${second_revision}\"")" 201
expect "a versão publicada é a 1" "$(field .number)" 1
expect "a versão nasce ativa" "$(field .active)" true
expect "a versão nasce com a semântica 6" "$(field .semantics)" 6
expect "a versão vem da revisão publicada" "$(field .sourceRevision)" "${second_revision}"
expect "a versão volta com o endereço no Location" "$(header_value location)" "${process_path}/versions/1"
expect "repetir a mesma chave responde 201" \
  "$(call_process POST "${process_path}/versions" -H "Idempotency-Key: smoke-${run_id}-publish" -H "If-Match: \"${second_revision}\"")" 201
expect "a repetição devolve a mesma versão" "$(field .number)" 1
expect "outra chave para a mesma revisão responde 409" \
  "$(call_process POST "${process_path}/versions" -H "Idempotency-Key: smoke-${run_id}-other" -H "If-Match: \"${second_revision}\"")" 409
expect "o 409 diz que a revisão já foi publicada" "$(field .error.code)" revision_already_published
expect "a mesma chave com outro pedido responde 409" \
  "$(call_process POST "${broken_path}/versions" -H "Idempotency-Key: smoke-${run_id}-publish" -H 'If-Match: "x"')" 409
expect "o 409 diz que a chave já foi usada" "$(field .error.code)" idempotency_key_reused
expect "ler o rascunho do processo com problema responde 200" "$(call_process GET "${broken_path}/draft")" 200
broken_revision="$(field .revision.id)"
readonly broken_revision
expect "publicar o documento com problema responde 422" \
  "$(call_process POST "${broken_path}/versions" -H "Idempotency-Key: smoke-${run_id}-broken" -H "If-Match: \"${broken_revision}\"")" 422
expect "o 422 diz que o grafo é inválido" "$(field .error.code)" invalid_graph
expect "o 422 traz os problemas do grafo" "$(field '.error.issues | length > 0')" true

expect "listar as versões responde 200" "$(call_process GET "${process_path}/versions")" 200
expect "a lista traz só a versão 1" "$(jq -c '[.items[].number]' "${body}")" "[1]"
expect "ler a versão 1 responde 200" "$(call_process GET "${process_path}/versions/1")" 200
expect "a versão traz o grafo publicado" "$(field '.document.graph.nodes[] | select(.id == "task-1") | .data.label')" Triagem
expect "ler uma versão que não existe responde 404" "$(call_process GET "${process_path}/versions/99")" 404
expect "ver o processo depois traz a última versão" "$(call_process GET "${process_path}")" 200
expect "a última versão do processo é a 1" "$(field .lastVersion)" 1

expect "salvar uma revisão nova depois da publicação responde 200" \
  "$(send_process_json PUT "${process_path}/draft" "$(document_body "${final_document}")" -H "If-Match: \"${second_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-draft-final")" 200
expect "comparar o rascunho com a versão 1 responde 200" \
  "$(call_process GET "${process_path}/comparisons?from=draft&to=1")" 200
expect "a comparação traz um nó mudado" "$(field '.nodes.changed | length')" 1
expect "a comparação traz o nome do nó mudado" "$(field '.nodes.changed[0].nodeId')" task-1
expect "comparar um lado inválido responde 400" \
  "$(call_process GET "${process_path}/comparisons?from=draft&to=zero")" 400

expect "desativar a versão 1 responde 204" "$(call_process POST "${process_path}/versions/1/deactivation" \
    -H "Idempotency-Key: smoke-${run_id}-deactivate")" 204
expect "repetir a desativação responde 204" "$(call_process POST "${process_path}/versions/1/deactivation" \
    -H "Idempotency-Key: smoke-${run_id}-deactivate-again")" 204
expect "a versão desativada continua legível" "$(call_process GET "${process_path}/versions/1")" 200
expect "a versão desativada sai de novos inícios" "$(field .active)" false
expect "desativar uma versão que não existe responde 404" "$(call_process POST "${process_path}/versions/99/deactivation" \
    -H "Idempotency-Key: smoke-${run_id}-deactivate-missing")" 404

expect "ver o processo antes de editar responde 200" "$(call_process GET "${process_path}")" 200
read_revision="$(field .revision)"
readonly read_revision
expect "editar a descrição com If-Match responde 200" \
  "$(send_process_json PATCH "${process_path}" '{"description":"Descrição nova"}' -H "If-Match: \"${read_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-edit")" 200
expect "o processo guarda a descrição nova" "$(field .description)" "Descrição nova"
edited_revision="$(field .revision)"
readonly edited_revision
expect "editar muda a revisão da definição" "$([[ "${edited_revision}" != "${read_revision}" ]] && echo true || echo false)" true
expect "editar com a revisão velha responde 412" \
  "$(send_process_json PATCH "${process_path}" '{"description":"Outra"}' -H "If-Match: \"${read_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-edit-stale")" 412
expect "editar sem If-Match responde 428" "$(send_process_json PATCH "${process_path}" '{"description":"Outra"}' \
    -H "Idempotency-Key: smoke-${run_id}-edit-unconditional")" 428
expect "arquivar sem If-Match responde 428" "$(call_process POST "${process_path}/archive" \
    -H "Idempotency-Key: smoke-${run_id}-archive-unconditional")" 428
expect "arquivar com If-Match responde 200" \
  "$(call_process POST "${process_path}/archive" -H "If-Match: \"${edited_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-archive")" 200
expect "o processo volta arquivado" "$(field .archived)" true
archived_revision="$(field .revision)"
readonly archived_revision
expect "a lista de ativos deixa o arquivado de fora" "$(call_process GET "${processes_path}")" 200
expect "só o outro processo está ativo" "$(jq -c '[.items[].name]' "${body}")" '["Reembolso"]'
expect "a lista de arquivados traz o processo" "$(call_process GET "${processes_path}?archived=true")" 200
expect "só o processo arquivado aparece" "$(jq -c '[.items[].name]' "${body}")" '["Admissão"]'
expect "restaurar com If-Match responde 200" \
  "$(call_process POST "${process_path}/restore" -H "If-Match: \"${archived_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-restore")" 200
expect "o processo volta ativo" "$(field .archived)" false

expect "copiar o processo com Idempotency-Key responde 201" \
  "$(call_process POST "${process_path}/duplicates" -H "Idempotency-Key: smoke-${run_id}-copy")" 201
copy_id="$(field .id)"
readonly copy_id
expect "a cópia é outro processo" "$(field ".id != \"${process_id}\"")" true
expect "a cópia nasce com a revisão 1 do rascunho" "$(field .draftRevision.number)" 1
expect "repetir a chave da cópia responde 201" \
  "$(call_process POST "${process_path}/duplicates" -H "Idempotency-Key: smoke-${run_id}-copy")" 201
expect "a repetição devolve a mesma cópia" "$(field .id)" "${copy_id}"
expect "ler o rascunho da cópia responde 200" "$(call_process GET "${processes_path}/${copy_id}/draft")" 200
expect "a cópia guarda o rascunho corrente da origem" \
  "$(field '.document.graph.nodes[] | select(.id == "task-1") | .data.label')" Análise

expect "ler o rascunho antes de voltar a uma revisão responde 200" "$(call_process GET "${process_path}/draft")" 200
current_revision="$(field .revision.id)"
readonly current_revision
expect "ler a revisão 1 responde 200" "$(call_process GET "${process_path}/draft/revisions/1")" 200
expect "a revisão 1 traz o documento da criação" \
  "$(field '.document.graph.nodes[] | select(.id == "task-1") | .data.label')" "Primeira etapa"
expect "voltar à revisão 1 sem If-Match responde 428" \
  "$(call_process POST "${process_path}/draft/revisions/1/restore" -H "Idempotency-Key: smoke-${run_id}-revert-unconditional")" 428
expect "voltar à revisão 1 responde 200" \
  "$(call_process POST "${process_path}/draft/revisions/1/restore" -H "If-Match: \"${current_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-revert")" 200
restored_number="$(field .revision.number)"
readonly restored_number
expect "a volta grava uma revisão nova" "${restored_number}" 4
expect "a revisão nova traz o documento da antiga" \
  "$(field '.document.graph.nodes[] | select(.id == "task-1") | .data.label')" "Primeira etapa"
expect "repetir a volta responde 200" \
  "$(call_process POST "${process_path}/draft/revisions/1/restore" -H "If-Match: \"${current_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-revert")" 200
expect "a repetição não grava outra revisão" "$(field .revision.number)" "${restored_number}"
expect "o histórico depois da volta responde 200" "$(call_process GET "${process_path}/draft/revisions")" 200
expect "o histórico diz de qual revisão a nova veio" \
  "$(jq -r --argjson number "${restored_number}" '.items[] | select(.number == $number) | .restoredFrom' "${body}")" 1

readonly sample_sets_path="${process_path}/sample-sets"
sample_set_body="$(jq -cn --argjson answers "${answers}" '{name: "Pedido aprovado", input: {}, answers: $answers}')"
readonly sample_set_body
expect "criar o conjunto de exemplo responde 201" \
  "$(send_process_json POST "${sample_sets_path}" "${sample_set_body}" -H "Idempotency-Key: smoke-${run_id}-sample")" 201
sample_set_id="$(field .sampleSetId)"
readonly sample_set_id
sample_set_etag="$(header_value etag)"
readonly sample_set_etag
expect "repetir a criação do conjunto responde 201" \
  "$(send_process_json POST "${sample_sets_path}" "${sample_set_body}" -H "Idempotency-Key: smoke-${run_id}-sample")" 201
expect "a repetição devolve o mesmo conjunto" "$(field .sampleSetId)" "${sample_set_id}"
expect "listar os conjuntos responde 200" "$(call_process GET "${sample_sets_path}")" 200
expect "a lista traz o conjunto pelo nome" "$(jq -c '[.items[].name]' "${body}")" '["Pedido aprovado"]'
expect "a lista não traz os valores" "$(field '.items[0] | has("answers") or has("input")')" false
expect "abrir o conjunto responde 200" "$(call_process GET "${sample_sets_path}/${sample_set_id}")" 200
expect "o conjunto traz a resposta guardada" "$(field '.answers[0].step')" task-1
expect "apagar o conjunto sem If-Match responde 428" \
  "$(call_process DELETE "${sample_sets_path}/${sample_set_id}" -H "Idempotency-Key: smoke-${run_id}-sample-unconditional")" 428
expect "apagar o conjunto responde 204" \
  "$(call_process DELETE "${sample_sets_path}/${sample_set_id}" -H "If-Match: ${sample_set_etag}" \
    -H "Idempotency-Key: smoke-${run_id}-sample-removal")" 204
expect "o conjunto apagado responde 404" "$(call_process GET "${sample_sets_path}/${sample_set_id}")" 404
expect "a lista volta vazia" "$(call_process GET "${sample_sets_path}")" 200
expect "nenhum conjunto sobrou" "$(jq -c .items "${body}")" "[]"

expect "quem não tem papel no workspace é registrado no access" \
  "$(request GET "${access_url}/me" -H "Authorization: Bearer ${outsider_token}")" 200
outsider_id="$(field .id)"
expect "sem papel, a lista responde 403" "$(call_outsider GET "${processes_path}")" 403
expect "sem papel, o catálogo responde 403" "$(call_outsider GET "/v1/workspaces/${workspace_id}/node-types")" 403
expect "sem papel, ver o processo responde 403" "$(call_outsider GET "${process_path}")" 403
expect "sem papel, criar responde 403" \
  "$(send_outsider_json POST "${processes_path}" "$(create_body Intruso "${valid_document}")" \
    -H "Idempotency-Key: smoke-${run_id}-intruder-create")" 403
expect "sem papel, salvar o rascunho responde 403" \
  "$(send_outsider_json PUT "${process_path}/draft" "$(document_body "${valid_document}")" -H "If-Match: \"${second_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-intruder-draft")" 403
expect "sem papel, publicar responde 403" \
  "$(call_outsider POST "${process_path}/versions" -H "Idempotency-Key: smoke-${run_id}-intruder" -H "If-Match: \"${second_revision}\"")" 403
expect "o 403 traz o código forbidden" "$(field .error.code)" forbidden

exit "${failed}"

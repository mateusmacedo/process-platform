#!/usr/bin/env bash
# Smoke test do BFF no Floci contra o Cognito do Floci: entrar pelo fluxo de
# código com PKCE, ler a sessão com a autorização do access, chegar ao board
# pelo repasse (no modo HTTP, pela origem do painel, e na Lambda implantada),
# renovar e sair. Pede o painel e o BFF do env backoffice no ar (pnpm nx dev
# backoffice) e a Lambda implantada depois da última troca do
# backoffice/panel/base-url (pnpm nx deploy backoffice-bff), ADR 0050.
#
# NOTE: o script faz o papel do navegador com um pote de cookies, na origem do
# painel, que leva /auth, /access e /panel-api ao BFF; o retorno do login volta
# para ela, e a chamada ao /auth/callback é feita aqui, com o código que o
# provedor devolveu.
# Cria um usuário e um workspace descartáveis; na saída, apaga o usuário e,
# direto nas tabelas e no bucket, o que o workspace e a pessoa deixaram, porque
# nem o board nem o access excluem o que o teste criou.
set -euo pipefail

cd "$(dirname "$0")/.."
source scripts/local-env.sh

readonly bff="${PUBLIC_BASE_URL}"
readonly work_dir="$(mktemp -d)"
readonly jar="${work_dir}/cookies.txt"
readonly run_id="$(date +%s).$$"
readonly email="bff-smoke.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
readonly pool_id="$(contract_value platform/cognito-user-pool/id)"
readonly board_table="$(contract_value board/table/name)"
readonly bucket="$(contract_value board/attachments-bucket/name)"
readonly access_table="$(contract_value access/table/name)"
readonly process_table="$(contract_value process/table/name)"
readonly drafts_bucket="$(contract_value process/drafts-bucket/name)"
# NOTE: o teto do anexo no board; no teto, o envio em base64 e a resposta
# binária são os maiores que o repasse leva.
readonly attachment_bytes=512000
readonly headers="${work_dir}/headers"
readonly upload="${work_dir}/upload.bin"
readonly upload_json="${work_dir}/upload.json"
readonly download="${work_dir}/download.bin"
readonly json_content_type='Content-Type: application/json'
# NOTE: com a origem em https, o BFF prefixa os cookies com __Host- (README do
# BFF, Configuração).
cookie_prefix=""
[[ "${PUBLIC_BASE_URL}" == https://* ]] && cookie_prefix="__Host-"
readonly cookie_prefix
readonly id_cookie="${cookie_prefix}bo_id"
workspace_id=""
person_id=""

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

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_board_items() {
  aws dynamodb scan --table-name "${board_table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' --output json \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" | delete_items "${board_table}"
}

delete_process_items() {
  aws dynamodb scan --table-name "${process_table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' --output json \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#\"}}" | delete_items "${process_table}"
}

# WHY: o bucket é versionado; a remoção pela rota deixa a versão antiga e o
# marcador de exclusão, que só saem apagando cada versão.
delete_object_versions() {
  local target_bucket="$1"
  aws s3api list-object-versions --bucket "${target_bucket}" --prefix "${workspace_id}/" --output json |
    jq -c '((.Versions // []) + (.DeleteMarkers // []))[] | {Key, VersionId}' |
    while read -r version; do
      aws s3api delete-object --bucket "${target_bucket}" --key "$(jq -r .Key <<<"${version}")" \
        --version-id "$(jq -r .VersionId <<<"${version}")" >/dev/null
    done
}

# NOTE: o item da outbox mora fora da partição do workspace
# (WS#<id>#OUTBOX#<eventId>), por isso a varredura além da consulta.
delete_workspace() {
  aws dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' --output json \
    --expression-attribute-values "{\":pk\":{\"S\":\"WORKSPACE#${workspace_id}\"}}" | delete_items "${access_table}"
  aws dynamodb scan --table-name "${access_table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :outbox)' --output json \
    --expression-attribute-values "{\":outbox\":{\"S\":\"WS#${workspace_id}#OUTBOX#\"}}" | delete_items "${access_table}"
}

# NOTE: os vínculos de identidade e de e-mail ficam fora da partição da pessoa
# (sk LINK, com o personId), por isso a varredura além da consulta.
delete_person() {
  [[ -n "${person_id}" && "${person_id}" != null ]] || return 0
  aws dynamodb query --table-name "${access_table}" --key-condition-expression 'pk = :pk' --output json \
    --expression-attribute-values "{\":pk\":{\"S\":\"PERSON#${person_id}\"}}" | delete_items "${access_table}"
  aws dynamodb scan --table-name "${access_table}" --consistent-read \
    --filter-expression 'personId = :id AND sk = :link' --output json \
    --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
    delete_items "${access_table}"
}

cleanup() {
  aws cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_board_items || true
    delete_process_items || true
    delete_object_versions "${bucket}" || true
    delete_object_versions "${drafts_bucket}" || true
    delete_workspace || true
  fi
  delete_person || true
  [[ "${failed}" == 0 ]] || echo "Log do BFF: aws --endpoint-url ${AWS_ENDPOINT_URL} logs tail /ecs/backoffice-bff --since 10m" >&2
}
trap cleanup EXIT

# WHY: -k porque a origem do painel no Floci usa o certificado autoassinado de
# localhost da plataforma (ADR 0050); o smoke confere o caminho, e não a cadeia.
status_of() {
  curl -ksS -o "${work_dir}/body" -w '%{http_code}' -b "${jar}" -c "${jar}" "$@"
}

call_panel() {
  local method="$1" url="$2"
  shift 2
  curl -ksS -o "${work_dir}/body" -D "${headers}" -w '%{http_code}' --max-time 60 -b "${jar}" -c "${jar}" \
    -X "${method}" "$@" "${url}"
}

# NOTE: toda escrita do board exige a chave de idempotência; o nome dado a cada
# comando a torna única no teste. A origem é a do painel, como no navegador.
write_panel() {
  local method="$1" url="$2" key="$3"
  shift 3
  call_panel "${method}" "${url}" -H "Origin: ${PUBLIC_BASE_URL}" -H "Idempotency-Key: bff-smoke-${run_id}-${key}" "$@"
}

write_panel_json() {
  local method="$1" url="$2" key="$3" json="$4"
  shift 4
  write_panel "${method}" "${url}" "${key}" -H "${json_content_type}" --data "${json}" "$@"
}

download_from() {
  local url="$1"
  shift
  curl -ksS -o "${download}" -D "${headers}" -w '%{http_code}' --max-time 60 -b "${jar}" -c "${jar}" "$@" "${url}"
}

# WHY: os cookies da origem em https saem com Secure, e o curl não os manda à
# Lambda, que o smoke chama por http no API Gateway do Floci; vão no cabeçalho,
# como o navegador os mandaria à mesma origem.
jar_cookie_header() {
  local cookies
  cookies="$(awk -F'\t' '!/^# / && NF >= 7 { printf "%s=%s; ", $6, $7 }' "${jar}")"
  printf 'Cookie: %s' "${cookies%; }"
}

header_value() {
  local name="$1"
  grep -i "^${name}:" "${headers}" | head -n 1 | cut -d ' ' -f 2- | tr -d '\r' || true
}

sha256_of() {
  local file="$1"
  sha256sum "${file}" | cut -d ' ' -f 1
}

expect_download_headers() {
  local where="$1"
  expect "${where}: o anexo volta como application/octet-stream" "$(header_value content-type)" application/octet-stream
  expect "${where}: o anexo volta para baixar com o nome dele" "$(header_value content-disposition)" \
    "attachment; filename=\"smoke.bin\"; filename*=UTF-8''smoke.bin"
  expect "${where}: o anexo volta com nosniff" "$(header_value x-content-type-options)" nosniff
  expect "${where}: o anexo volta sem cache" "$(header_value cache-control)" no-store
}

redirect_of() {
  curl -ksS -o /dev/null -D - -b "${jar}" -c "${jar}" "$@" | tr -d '\r' | sed -n 's/^[Ll]ocation: //p'
}

# NOTE: sem sessão, /auth/session responde 401 quando o painel e o BFF estão de
# pé; a primeira compilação do painel pode levar meio minuto.
wait_until_ready() {
  local attempt
  for ((attempt = 1; attempt <= 30; attempt++)); do
    if [[ "$(curl -ks -o /dev/null -w '%{http_code}' --max-time 60 "${bff}/auth/session")" == 401 ]]; then
      return 0
    fi
    sleep 2
  done
  return 1
}

form_field() {
  local name="$1"
  grep -o -E "<input type=\"hidden\" name=\"${name}\" value=\"[^\"]*\"" "${work_dir}/login.html" | sed -E 's/.*value="([^"]*)"/\1/'
}

sign_in_at_provider() {
  local authorize_url="$1"
  local login_url
  login_url="$(redirect_of "${authorize_url}")"
  curl -sS -b "${jar}" -c "${jar}" -o "${work_dir}/login.html" "${AWS_ENDPOINT_URL}${login_url}"

  local field
  local -a form=()
  for field in _csrf response_type client_id redirect_uri scope state code_challenge code_challenge_method; do
    form+=(--data-urlencode "${field}=$(form_field "${field}")")
  done
  redirect_of "${form[@]}" --data-urlencode "username=${email}" --data-urlencode "password=${password}" \
    "${AWS_ENDPOINT_URL}/cognito-idp/login"
}

[[ -n "${BOARD_BASE_URL}" ]] || { fail "o board não está implantado no Floci (pnpm nx deploy board)"; exit 1; }
[[ -n "${PROCESS_BASE_URL}" ]] || { fail "o process não está implantado no Floci (pnpm nx deploy process)"; exit 1; }
[[ -n "${RUN_BASE_URL}" ]] || { fail "o run não está implantado no Floci (pnpm nx deploy run)"; exit 1; }
[[ -n "${TASK_BASE_URL}" ]] || { fail "o task não está implantado no Floci (pnpm nx deploy task)"; exit 1; }
[[ -n "${INTEGRATION_BASE_URL}" ]] || { fail "o integration não está implantado no Floci (pnpm nx deploy integration)"; exit 1; }
lambda_api_id="$(aws apigatewayv2 get-apis --query "Items[?Name=='local-backoffice-bff'].ApiId | [0]" --output text)"
[[ -n "${lambda_api_id}" && "${lambda_api_id}" != None ]] ||
  { fail "o BFF não está implantado no Floci (pnpm nx deploy backoffice-bff)"; exit 1; }
readonly lambda_bff="${AWS_ENDPOINT_URL}/_aws/execute-api/${lambda_api_id}/\$default"

wait_until_ready || { fail "o painel e o BFF do Floci não respondem em ${bff} (pnpm nx dev backoffice)"; exit 1; }

aws cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value='BFF Smoke' >/dev/null
aws cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins

expect "sem sessão, /auth/session responde 401" "$(status_of "${bff}/auth/session")" 401
expect "sem sessão, as entradas externas respondem 401" \
  "$(status_of "${bff}/panel-api/v1/workspaces/sem-sessao/inbound-integrations")" 401

authorize_url="$(redirect_of "${bff}/auth/login?returnTo=/quadro")"
expect "/auth/login manda para o provedor" "${authorize_url%%\?*}" "${AWS_ENDPOINT_URL}/cognito-idp/oauth2/authorize"

panel_callback="$(sign_in_at_provider "${authorize_url}")"
expect "o provedor volta para o painel" "${panel_callback%%\?*}" "${PUBLIC_BASE_URL}/auth/callback"

after_login="$(redirect_of "${bff}/auth/callback?${panel_callback#*\?}")"
expect "/auth/callback volta para o destino pedido" "${after_login}" "${PUBLIC_BASE_URL}/quadro"

expect "com sessão, /auth/session responde 200" "$(status_of "${bff}/auth/session")" 200
person_id="$(jq -r .user.personId "${work_dir}/body")"
expect "a sessão é da pessoa que entrou" "$(jq -r .user.email "${work_dir}/body")" "${email}"
expect "o nome exibido vem do provedor" "$(jq -r .user.displayName "${work_dir}/body")" "BFF Smoke"
expect "a administração da plataforma vem do access" "$(jq -r .platformAdmin "${work_dir}/body")" true
expect "a sessão traz a lista de workspaces" "$(jq -r '.workspaces | type' "${work_dir}/body")" array

replay="$(redirect_of "${bff}/auth/callback?${panel_callback#*\?}")"
expect "o mesmo retorno não vale duas vezes" "${replay}" "${PUBLIC_BASE_URL}/entrar?erro=invalido"

expect "o access cria o workspace do teste pelo BFF" \
  "$(call_panel POST "${bff}/access/workspaces" -H "Origin: ${PUBLIC_BASE_URL}" -H "${json_content_type}" \
    --data "{\"name\":\"Smoke BFF ${run_id}\"}")" 201
workspace_id="$(jq -r .id "${work_dir}/body")"
readonly boards_url="${bff}/panel-api/v1/workspaces/${workspace_id}/boards"
readonly cards_url="${bff}/panel-api/v1/workspaces/${workspace_id}/cards"

expect "o board responde a lista de quadros pelo BFF" "$(call_panel GET "${boards_url}")" 200
expect "a lista do workspace novo vem vazia" "$(jq -c .items "${work_dir}/body")" "[]"
expect "a resposta leva o id da requisição" "$([[ -n "$(header_value x-request-id)" ]] && echo sim)" sim
expect "criar o quadro pelo BFF responde 201" "$(write_panel_json POST "${boards_url}" board '{"name":"Quadro smoke"}')" 201
board_id="$(jq -r .id "${work_dir}/body")"
expect "o quadro volta com a revisão no ETag" "$(header_value etag)" "\"$(jq -r .revision "${work_dir}/body")\""
expect "repetir a mesma chave pelo BFF devolve o mesmo quadro" \
  "$(write_panel_json POST "${boards_url}" board '{"name":"Quadro smoke"}') $(jq -r .id "${work_dir}/body")" "201 ${board_id}"
expect "acrescentar a coluna responde 201" \
  "$(write_panel_json POST "${boards_url}/${board_id}/columns" column '{"name":"A fazer"}')" 201
column_id="$(jq -r .id "${work_dir}/body")"
expect "criar o cartão responde 201" \
  "$(write_panel_json POST "${boards_url}/${board_id}/cards" card "{\"columnId\":\"${column_id}\",\"title\":\"Cartão\"}")" 201
card_id="$(jq -r .id "${work_dir}/body")"
expect "editar com revisão velha responde o 412 do board" \
  "$(write_panel_json PATCH "${cards_url}/${card_id}" stale-edit '{"title":"Outro"}' -H 'If-Match: "99"')" 412
expect "o 412 volta com o código do board" "$(jq -r .error.code "${work_dir}/body")" precondition_failed

head -c "${attachment_bytes}" /dev/urandom >"${upload}"
jq -n --rawfile content <(base64 -w 0 "${upload}") \
  '{name: "smoke.bin", mediaType: "application/octet-stream", content: $content}' >"${upload_json}"
expect "anexar 500 KB pelo BFF responde 201" \
  "$(write_panel POST "${cards_url}/${card_id}/attachments" attachment -H "${json_content_type}" \
    --data-binary "@${upload_json}")" 201
attachment_id="$(jq -r .id "${work_dir}/body")"
expect "o anexo guarda o tamanho decodificado" "$(jq -r .size "${work_dir}/body")" "${attachment_bytes}"
expect "baixar o anexo pelo BFF responde 200" \
  "$(download_from "${cards_url}/${card_id}/attachments/${attachment_id}/content")" 200
expect "pelo BFF, o anexo volta com os mesmos bytes" "$(sha256_of "${download}")" "$(sha256_of "${upload}")"
expect_download_headers "pelo BFF"

head -c "$((attachment_bytes + 1))" /dev/urandom >"${work_dir}/too-large.bin"
jq -n --rawfile content <(base64 -w 0 "${work_dir}/too-large.bin") \
  '{name: "grande.bin", mediaType: "application/octet-stream", content: $content}' >"${work_dir}/too-large.json"
expect "o anexo acima do teto responde o 413 do board" \
  "$(write_panel POST "${cards_url}/${card_id}/attachments" too-large -H "${json_content_type}" \
    --data-binary "@${work_dir}/too-large.json")" 413
expect "o 413 volta com o código do board" "$(jq -r .error.code "${work_dir}/body")" attachment_too_large
expect "rota fora da lista responde 404 do BFF" \
  "$(call_panel GET "${bff}/panel-api/v1/workspaces/${workspace_id}/outra") $(jq -r .error.code "${work_dir}/body")" "404 not_found"
expect "a rota antiga dos quadros não passa mais" "$(call_panel GET "${bff}/panel-api/boards")" 404

readonly process_document='{"version":2,"lanes":[],"graph":{"nodes":[{"id":"start","type":"start","position":{"x":0,"y":0},"data":{"label":"Início","trigger":"manual"}}],"edges":[]}}'
readonly processes_url="${bff}/panel-api/v1/workspaces/${workspace_id}/processes"
expect "o process responde a lista de processos pelo BFF" "$(call_panel GET "${processes_url}")" 200
expect "a lista de processos do workspace novo vem vazia" "$(jq -c .items "${work_dir}/body")" "[]"
expect "o process responde o catálogo de nós pelo BFF" \
  "$(call_panel GET "${bff}/panel-api/v1/workspaces/${workspace_id}/node-types")" 200
expect "o catálogo traz os 20 tipos de nó" "$(jq -r '.items | length' "${work_dir}/body")" 20
expect "criar o processo pelo BFF responde 201" \
  "$(write_panel_json POST "${processes_url}" process \
    "$(jq -cn --argjson document "${process_document}" '{name: "Processo smoke", document: $document}')")" 201
process_id="$(jq -r .id "${work_dir}/body")"
expect "o processo volta com a revisão no ETag" "$(header_value etag)" "\"$(jq -r .revision "${work_dir}/body")\""
expect "ler o rascunho do processo pelo BFF responde 200" "$(call_panel GET "${processes_url}/${process_id}/draft")" 200
expect "salvar o rascunho sem If-Match responde o 428 do process" \
  "$(write_panel_json PUT "${processes_url}/${process_id}/draft" draft \
    "$(jq -cn --argjson document "${process_document}" '{document: $document}')")" 428
expect "o 428 volta com o código do process" "$(jq -r .error.code "${work_dir}/body")" precondition_required

expect "o run responde a lista de execuções pelo BFF" \
  "$(call_panel GET "${bff}/panel-api/v1/workspaces/${workspace_id}/runs")" 200
expect "o task responde a lista de tarefas pelo BFF" \
  "$(call_panel GET "${bff}/panel-api/v1/workspaces/${workspace_id}/tasks")" 200
expect "as entradas externas respondem a lista pelo BFF" \
  "$(call_panel GET "${bff}/panel-api/v1/workspaces/${workspace_id}/inbound-integrations")" 200
expect "a lista de entradas do workspace novo vem vazia" "$(jq -c .items "${work_dir}/body")" "[]"

readonly lambda_cards_url="${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/cards"
expect "na Lambda, a lista de quadros responde 200" \
  "$(call_panel GET "${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/boards" -H "$(jar_cookie_header)")" 200
expect "na Lambda, a lista traz o quadro criado" "$(jq -r '.items[0].id' "${work_dir}/body")" "${board_id}"
expect "na Lambda, a lista de processos responde 200" \
  "$(call_panel GET "${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/processes" -H "$(jar_cookie_header)")" 200
expect "na Lambda, a lista traz o processo criado" "$(jq -r '.items[0].id' "${work_dir}/body")" "${process_id}"
expect "na Lambda, a lista de execuções responde 200" \
  "$(call_panel GET "${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/runs" -H "$(jar_cookie_header)")" 200
expect "na Lambda, a lista de tarefas responde 200" \
  "$(call_panel GET "${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/tasks" -H "$(jar_cookie_header)")" 200
expect "na Lambda, a lista de entradas externas responde 200" \
  "$(call_panel GET "${lambda_bff}/panel-api/v1/workspaces/${workspace_id}/inbound-integrations" -H "$(jar_cookie_header)")" 200
expect "na Lambda, anexar 500 KB responde 201" \
  "$(write_panel POST "${lambda_cards_url}/${card_id}/attachments" lambda-attachment -H "${json_content_type}" \
    --data-binary "@${upload_json}" -H "$(jar_cookie_header)")" 201
lambda_attachment_id="$(jq -r .id "${work_dir}/body")"
expect "na Lambda, baixar o anexo responde 200" \
  "$(download_from "${lambda_cards_url}/${card_id}/attachments/${lambda_attachment_id}/content" -H "$(jar_cookie_header)")" 200
expect "na Lambda, o anexo volta com os mesmos bytes" "$(sha256_of "${download}")" "$(sha256_of "${upload}")"
expect_download_headers "na Lambda"

expect "tirar o anexo pelo BFF responde 204" \
  "$(write_panel DELETE "${cards_url}/${card_id}/attachments/${attachment_id}" attachment-removal)" 204

cp "${jar}" "${work_dir}/before-logout.txt"
sed -i "/\t${id_cookie}\t/d" "${jar}"
expect "sem o ID token, a sessão é renovada" "$(status_of "${bff}/auth/session")" 200
expect "a renovação regrava o cookie do ID token" "$(grep -c $'\t'"${id_cookie}"$'\t' "${jar}")" 1

expect "sair pedido por outro site é recusado" "$(status_of -X POST -H 'Sec-Fetch-Site: cross-site' "${bff}/auth/logout")" 403
expect "sair pelo painel responde 200" "$(status_of -X POST -H "Origin: ${PUBLIC_BASE_URL}" "${bff}/auth/logout")" 200
logout_url="$(jq -r .logoutUrl "${work_dir}/body")"
expect "o sair devolve o endereço do provedor" "${logout_url%%\?*}" "${OIDC_LOGOUT_URL}"
expect "depois de sair, /auth/session responde 401" "$(status_of "${bff}/auth/session")" 401

cp "${work_dir}/before-logout.txt" "${jar}"
sed -i "/\t${id_cookie}\t/d" "${jar}"
expect "o refresh token antigo foi revogado" "$(status_of "${bff}/auth/session")" 401

exit "${failed}"

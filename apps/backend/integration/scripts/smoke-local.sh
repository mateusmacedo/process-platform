#!/usr/bin/env bash
# Smoke do integration no Floci: workspace e quadro descartáveis, inscrição para
# um receptor local, movimento de cartão pela API do board, entrega assinada,
# listagem, reenvio e exclusão. Ao fim, apaga o que gravou (tabelas, segredo e Cognito).
# WHY: o receptor escuta em todas as interfaces numa porta fixa, porque o Lambda
# do consumidor no Floci só o alcança pelo gateway da rede; a lista de destinos
# liberados é WEBHOOK_LOCAL_ALLOWLIST no deploy do integration-consumer.
set -euo pipefail
readonly json_content_type='Content-Type: application/json'
readonly pedido_smoke_body='{"title":"Pedido smoke"}'

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly service=integration
readonly consumer_functions="integration-consumer-local"
run_id="$(date +%s).$$"
readonly run_id
readonly email="${service}-smoke.${run_id}@example.com"
readonly password='Smoke-Senha-12345'
receiver_host="${SMOKE_RECEIVER_HOST:-$(docker network inspect process-platform-floci --format '{{(index .IPAM.Config 0).Gateway}}')}"
readonly receiver_host
readonly receiver_port="${SMOKE_RECEIVER_PORT:-18080}"
readonly secret_prefix="process-platform/local/${service}/webhooks/"
work_dir="$(mktemp -d)"
readonly work_dir
readonly body="${work_dir}/body"
readonly headers="${work_dir}/headers"
readonly received="${work_dir}/received.jsonl"
receiver_pid=""
access_token=""
person_id=""
workspace_id=""
webhook_id=""
secret_name=""
inbound_client_id=""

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
board_url="$(ssm_value board/api/base-url 2>/dev/null)" ||
  { fail "o board não está implantado no Floci (pnpm nx deploy board)"; exit 1; }
readonly board_url
pool_id="$(ssm_value platform/cognito-user-pool/id)"
readonly pool_id
integration_table="$(ssm_value "${service}/table/name")"
readonly integration_table
board_table="$(ssm_value board/table/name)"
readonly board_table
access_table="$(ssm_value access/table/name)"
readonly access_table

allowlist="$(aws_local lambda get-function-configuration --function-name "${consumer_functions}-deliveries" \
  --query 'Environment.Variables.WEBHOOK_LOCAL_ALLOWLIST' --output text 2>/dev/null || true)"
if [[ "${allowlist}" != "${receiver_host}:${receiver_port}" ]]; then
  fail "o deliveries não libera ${receiver_host}:${receiver_port} (lista atual: '${allowlist}'); implante com WEBHOOK_LOCAL_ALLOWLIST=${receiver_host}:${receiver_port} pnpm nx deploy integration-consumer"
  exit 1
fi

delete_items() {
  local table="$1"
  jq -c '.Items[] | {pk, sk}' | while read -r key; do
    aws_local dynamodb delete-item --table-name "${table}" --key "${key}" >/dev/null
  done
}

delete_workspace_items() {
  local table="$1" prefix="$2"
  aws_local dynamodb scan --table-name "${table}" --consistent-read --projection-expression 'pk, sk' \
    --filter-expression 'begins_with(pk, :prefix)' \
    --expression-attribute-values "{\":prefix\":{\"S\":\"${prefix}\"}}" | delete_items "${table}"
}

cleanup() {
  if [[ -n "${receiver_pid}" ]]; then
    kill "${receiver_pid}" 2>/dev/null || true
  fi
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  if [[ -n "${inbound_client_id}" ]]; then
    aws_local cognito-idp delete-user-pool-client --user-pool-id "${pool_id}" \
      --client-id "${inbound_client_id}" >/dev/null 2>&1 || true
  fi
  if [[ -n "${secret_name}" ]]; then
    aws_local secretsmanager delete-secret --secret-id "${secret_name}" --force-delete-without-recovery >/dev/null 2>&1 || true
  fi
  if [[ -n "${workspace_id}" && "${workspace_id}" != null ]]; then
    delete_workspace_items "${integration_table}" "WS#${workspace_id}" || true
    delete_workspace_items "${board_table}" "WS#${workspace_id}#" || true
    delete_workspace_items "${access_table}" "WORKSPACE#${workspace_id}" || true
  fi
  if [[ -n "${person_id}" && "${person_id}" != null ]]; then
    aws_local dynamodb scan --table-name "${access_table}" --filter-expression 'personId = :id AND sk = :link' \
      --expression-attribute-values "{\":id\":{\"S\":\"${person_id}\"},\":link\":{\"S\":\"LINK\"}}" |
      delete_items "${access_table}" || true
    aws_local dynamodb delete-item --table-name "${access_table}" \
      --key "{\"pk\":{\"S\":\"PERSON#${person_id}\"},\"sk\":{\"S\":\"PROFILE\"}}" >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

request() {
  local method="$1" url="$2"
  shift 2
  curl -sS -o "${body}" -D "${headers}" -w '%{http_code}' --max-time 60 -X "${method}" "$@" "${url}"
}

header_value() {
  local name="$1"
  awk -v name="$(printf '%s' "${name}" | tr '[:upper:]' '[:lower:]')" \
    'BEGIN { FS = ": " } tolower($1) == name { sub(/\r$/, "", $2); print $2 }' "${headers}"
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
    -H "${json_content_type}" --data "${json}" "$@"
}

call_board() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${board_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_board_json() {
  local method="$1" path="$2" key="$3" json="$4"
  call_board "${method}" "${path}" -H "Idempotency-Key: smoke-${run_id}-${key}" \
    -H "${json_content_type}" --data "${json}"
}

call_api() {
  local method="$1" path="$2"
  shift 2
  request "${method}" "${api_url}${path}" -H "Authorization: Bearer ${access_token}" "$@"
}

send_api_json() {
  local method="$1" path="$2" key="$3" json="$4"
  call_api "${method}" "${path}" -H "Idempotency-Key: smoke-${run_id}-${key}" \
    -H "${json_content_type}" --data "${json}"
}

# WHY: o receptor é um servidor HTTP de biblioteca padrão, que grava cada pedido
# em linhas JSON e responde 200; a verificação da assinatura é feita fora dele,
# pelo smoke, com o segredo lido da criação.
start_receiver() {
  python3 -u -c '
import http.server, json, sys
out = open(sys.argv[2], "a", buffering=1)
class Receiver(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        size = int(self.headers.get("Content-Length", 0))
        raw = self.rfile.read(size).decode("utf-8")
        headers = {k.lower(): v for k, v in self.headers.items()}
        out.write(json.dumps({"path": self.path, "headers": headers, "body": raw}) + "\n")
        self.send_response(200)
        self.send_header("Content-Length", "2")
        self.end_headers()
        self.wfile.write(b"ok")
    def log_message(self, *args):
        pass
http.server.ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), Receiver).serve_forever()
' "${receiver_port}" "${received}" >"${work_dir}/receiver.log" 2>&1 &
  receiver_pid=$!
  local attempt
  for attempt in $(seq 1 30); do
    if curl -s -o /dev/null --max-time 2 "http://127.0.0.1:${receiver_port}/" 2>/dev/null; then
      return 0
    fi
    sleep 0.5
  done
  return 1
}

wait_for_lines() {
  local wanted="$1" seconds="$2" waited=0
  while (( waited < seconds )); do
    if [[ -f "${received}" && "$(wc -l <"${received}")" -ge "${wanted}" ]]; then
      return 0
    fi
    sleep 2
    waited=$((waited + 2))
  done
  return 1
}

# NOTE: a verificação é independente do código do serviço: recalcula o HMAC com
# o segredo da criação e confere os cabeçalhos e os campos do envelope. A saída
# nunca mostra o segredo nem o corpo.
verify_delivery() {
  local line="$1" workspace="$2" column="$3"
  SMOKE_SECRET="${secret}" python3 - "${line}" "${workspace}" "${column}" <<'PY'
import base64, hashlib, hmac, json, os, sys
line = json.loads(open(sys.argv[1]).readline())
workspace, column = sys.argv[2], sys.argv[3]
headers, raw = line["headers"], line["body"]
key = base64.b64decode(os.environ["SMOKE_SECRET"][len("whsec_"):])
signed = f"{headers.get('webhook-id', '')}.{headers.get('webhook-timestamp', '')}.{raw}"
expected = "v1," + base64.b64encode(hmac.new(key, signed.encode(), hashlib.sha256).digest()).decode()
envelope = json.loads(raw)
checks = {
    "assinatura": hmac.compare_digest(expected, headers.get("webhook-signature", "")),
    "timestamp-em-segundos": headers.get("webhook-timestamp", "").isdigit(),
    "id-do-cabecalho": headers.get("webhook-id") == envelope.get("id"),
    "envelope": set(envelope) == {"id", "type", "event", "version", "occurredAt", "workspaceId", "data"}
        and envelope["type"] == "integration.webhook-event.v1"
        and envelope["event"] == "card.moved" and envelope["version"] == 1
        and envelope["workspaceId"] == workspace,
    "dado": envelope.get("data", {}).get("toColumnId") == column,
}
failed = [name for name, passed in checks.items() if not passed]
print("ok" if not failed else "falha em " + ", ".join(failed))
PY
}

start_receiver || { fail "o receptor local não subiu na porta ${receiver_port}"; exit 1; }
ok "o receptor local escuta em ${receiver_port}"

expect "sem token, a lista de webhooks responde 401" \
  "$(request GET "${api_url}/v1/workspaces/smoke/webhooks")" 401
expect "o health do integration responde 200 sem token" "$(request GET "${api_url}/health")" 200

aws_local cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value="Smoke ${service}" >/dev/null
aws_local cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent >/dev/null
aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins >/dev/null
access_token="$(bash "${repo_root}/infra/terraform/scripts/cognito-password-login.sh" "${email}" "${password}" | jq -r .access_token)"

expect "o access registra a pessoa no /me" "$(call_access GET /me)" 200
person_id="$(jq -r .id "${body}")"
expect "o access cria o workspace do teste" \
  "$(send_access_json POST /workspaces workspace "{\"name\":\"Smoke integration ${run_id}\"}")" 201
workspace_id="$(jq -r .id "${body}")"
readonly ws_path="/v1/workspaces/${workspace_id}"
expect "o access mostra o workspace com o papel inicial" "$(call_access GET "/workspaces/${workspace_id}")" 200
admin_role="$(jq -r '.roles[] | select(.name == "Administrador") | .id' "${body}")"
expect "a pessoa entra no workspace como administradora" \
  "$(send_access_json PUT "/workspaces/${workspace_id}/members/${person_id}" member "{\"roles\":[\"${admin_role}\"]}" -H 'If-Match: "0"')" 200

expect "criar o quadro responde 201" \
  "$(send_board_json POST "${ws_path}/boards" board '{"name":"Quadro integration"}')" 201
board_id="$(jq -r .id "${body}")"
readonly board_path="${ws_path}/boards/${board_id}"
expect "acrescentar a coluna A fazer responde 201" \
  "$(send_board_json POST "${board_path}/columns" column-todo '{"name":"A fazer"}')" 201
todo_column="$(jq -r .id "${body}")"
expect "acrescentar a coluna Feito responde 201" \
  "$(send_board_json POST "${board_path}/columns" column-done '{"name":"Feito"}')" 201
done_column="$(jq -r .id "${body}")"
expect "criar o cartão responde 201" \
  "$(send_board_json POST "${board_path}/cards" card "{\"columnId\":\"${todo_column}\",\"title\":\"Cartão smoke\"}")" 201
card_id="$(jq -r .id "${body}")"

readonly webhooks_path="${ws_path}/webhooks"
url="http://${receiver_host}:${receiver_port}/hook"
expect "criar a inscrição para card.moved responde 201" \
  "$(send_api_json POST "${webhooks_path}" subscription "{\"name\":\"Receptor smoke\",\"url\":\"${url}\",\"events\":[\"card.moved.v1\"],\"enabled\":true}")" 201
webhook_id="$(jq -r .id "${body}")"
secret="$(jq -r .secret "${body}")"
secret_name="${secret_prefix}${workspace_id}/${webhook_id}"
subscription_revision="$(jq -r .revision "${body}")"
expect "a listagem não devolve o segredo" \
  "$(call_api GET "${webhooks_path}" >/dev/null; jq -r '[.items[] | select(.secret != null)] | length' "${body}")" 0

expect "mover o cartão para Feito responde 200" \
  "$(send_board_json POST "${ws_path}/cards/${card_id}/moves" move "{\"columnId\":\"${done_column}\"}")" 200
if wait_for_lines 1 90; then
  ok "a entrega chega ao receptor"
else
  fail "a entrega não chegou ao receptor em 90 s"
fi

expect "a entrega chega assinada, com o envelope e o dado do evento" \
  "$(verify_delivery "${received}" "${workspace_id}" "${done_column}")" ok
delivery_id="$(head -n 1 "${received}" | jq -r '.headers["webhook-id"]')"
expect "a listagem mostra a entrega entregue" \
  "$(call_api GET "${webhooks_path}/${webhook_id}/deliveries" >/dev/null; jq -r --arg id "${delivery_id}" \
    '[.items[] | select(.id == $id) | .state] | first' "${body}")" delivered

expect "o reenvio responde 202" \
  "$(send_api_json POST "${webhooks_path}/${webhook_id}/deliveries/${delivery_id}/redeliveries" redeliver '{}')" 202
expect "a varredura de entregas pode ser chamada direto no Lambda" \
  "$(aws_local lambda invoke --function-name "${consumer_functions}-delivery-sweep" "${work_dir}/sweep.json" \
    --query StatusCode --output text)" 200
if wait_for_lines 2 90; then
  expect "o reenvio chega com o mesmo webhook-id" \
    "$(sed -n '2p' "${received}" | jq -r '.headers["webhook-id"]')" "${delivery_id}"
else
  fail "o reenvio não chegou ao receptor em 90 s"
fi

expect "a exclusão da inscrição responde 204" \
  "$(call_api DELETE "${webhooks_path}/${webhook_id}" -H "If-Match: \"${subscription_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-delete")" 204
expect "a inscrição excluída sai da lista" \
  "$(call_api GET "${webhooks_path}" >/dev/null; jq -r --arg id "${webhook_id}" '[.items[] | select(.id == $id)] | length' "${body}")" 0
secret_name=""
readonly inbound_path="${ws_path}/inbound-integrations"
expect "criar a integração de entrada responde 201" \
  "$(send_api_json POST "${inbound_path}" inbound "{\"name\":\"Entrada smoke\",\"kind\":\"CREATE_CARD\",\"target\":{\"boardId\":\"${board_id}\",\"columnId\":\"${done_column}\"},\"enabled\":true}")" 201
inbound_id="$(jq -r .id "${body}")"
inbound_client_id="$(jq -r .clientId "${body}")"
inbound_secret="$(jq -r .clientSecret "${body}")"
inbound_token_url="$(jq -r .tokenUrl "${body}")"
inbound_revision="$(jq -r .revision "${body}")"
expect "a criação devolve o segredo do app client" \
  "$([[ -n "${inbound_secret}" && "${inbound_secret}" != null ]] && echo sim || echo nao)" sim
expect "a criação devolve o endereço de token do Cognito" \
  "$([[ "${inbound_token_url}" == */oauth2/token ]] && echo sim || echo nao)" sim
expect "o app client existe no pool do Cognito" \
  "$(aws_local cognito-idp describe-user-pool-client --user-pool-id "${pool_id}" \
    --client-id "${inbound_client_id}" --query 'UserPoolClient.ClientId' --output text)" "${inbound_client_id}"
expect "a listagem não devolve o segredo" \
  "$(call_api GET "${inbound_path}" >/dev/null; jq -r '[.items[] | select(.clientSecret != null)] | length' "${body}")" 0
expect "a repetição com a mesma chave responde 201 sem o segredo" \
  "$(send_api_json POST "${inbound_path}" inbound "{\"name\":\"Entrada smoke\",\"kind\":\"CREATE_CARD\",\"target\":{\"boardId\":\"${board_id}\",\"columnId\":\"${done_column}\"},\"enabled\":true}")" 201
expect "a repetição não devolve o segredo" "$(jq -r '.clientSecret // "nulo"' "${body}")" nulo
expect "as recepções da integração respondem 200" \
  "$(call_api GET "${inbound_path}/${inbound_id}/receptions")" 200
expect "alterar a integração com a revisão lida responde 200" \
  "$(call_api PATCH "${inbound_path}/${inbound_id}" -H "If-Match: \"${inbound_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-inbound-change" -H "${json_content_type}" \
    --data '{"name":"Entrada smoke renomeada","enabled":false}')" 200
inbound_revision="$(jq -r .revision "${body}")"
expect "revogar a integração responde 204" \
  "$(call_api DELETE "${inbound_path}/${inbound_id}" -H "If-Match: \"${inbound_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-inbound-revoke")" 204
expect "o app client revogado sai do pool" \
  "$(aws_local cognito-idp list-user-pool-clients --user-pool-id "${pool_id}" \
    --query "UserPoolClients[?ClientId=='${inbound_client_id}'].ClientId" --output text)" ""
inbound_client_id=""
expect "a integração revogada sai da lista" \
  "$(call_api GET "${inbound_path}" >/dev/null; jq -r '.items | length' "${body}")" 0
expect "criar a integração SIGNAL_RUN responde 201 sem alvo" \
  "$(send_api_json POST "${inbound_path}" inbound-signal '{"name":"Sinal smoke","kind":"SIGNAL_RUN","enabled":true}')" 201
signal_id="$(jq -r .id "${body}")"
signal_client_id="$(jq -r .clientId "${body}")"
expect "a SIGNAL_RUN não devolve alvo" "$(jq -r '.target // "nulo"' "${body}")" nulo
expect "revogar a SIGNAL_RUN responde 204" \
  "$(call_api DELETE "${inbound_path}/${signal_id}" -H "If-Match: \"$(jq -r .revision "${body}")\"" \
    -H "Idempotency-Key: smoke-${run_id}-inbound-signal-revoke")" 204
inbound_client_id="${signal_client_id}"

# NOTE: o token de máquina sai do Cognito (client_credentials) com o segredo da
# criação; a rota de eventos é chamada só com ele, nunca com o token da pessoa.
readonly inbound_token_scope="process-platform-services/integrations.ingest"
machine_token() {
  local client_id="$1" client_secret="$2"
  curl -sS --max-time 30 -X POST "${inbound_token_url}" -u "${client_id}:${client_secret}" \
    -d grant_type=client_credentials -d "scope=${inbound_token_scope}" | jq -r '.access_token // empty'
}
card_count() {
  call_board GET "${board_path}/cards?columnId=${todo_column}" >/dev/null
  jq -r --arg title "Pedido smoke" --arg column "${todo_column}" \
    '[(.items // [])[] | select(.title == $title and .columnId == $column)] | length' "${body}"
}
pending_outbox_count() {
  aws_local dynamodb scan --table-name "${integration_table}" --consistent-read --select COUNT \
    --filter-expression 'begins_with(pk, :prefix) AND attribute_exists(gsi3pk)' \
    --expression-attribute-values "{\":prefix\":{\"S\":\"WS#${workspace_id}#OUTBOX#\"}}" | jq -r .Count
}
wait_until() {
  local check="$1" expected="$2" attempt
  for attempt in $(seq 1 45); do
    if [[ "$(${check})" == "${expected}" ]]; then
      return 0
    fi
    sleep 2
  done
  return 1
}

expect "criar a integração de entrada do cartão responde 201" \
  "$(send_api_json POST "${inbound_path}" entry "{\"name\":\"Entrada cartão\",\"kind\":\"CREATE_CARD\",\"target\":{\"boardId\":\"${board_id}\",\"columnId\":\"${todo_column}\"},\"enabled\":true}")" 201
entry_id="$(jq -r .id "${body}")"
entry_revision="$(jq -r .revision "${body}")"
entry_client_id="$(jq -r .clientId "${body}")"
entry_secret="$(jq -r .clientSecret "${body}")"
readonly events_url="${api_url}${inbound_path}/${entry_id}/events"
entry_token="$(machine_token "${entry_client_id}" "${entry_secret}")"
expect "o Cognito emite o token de máquina da integração" \
  "$([[ -n "${entry_token}" ]] && echo sim || echo nao)" sim

expect "sem token, o evento responde 401" \
  "$(request POST "${events_url}" -H "${json_content_type}" \
    -H "Idempotency-Key: evt-${run_id}-anonimo" --data "${pedido_smoke_body}")" 401
expect "um token forjado responde 401" \
  "$(request POST "${events_url}" -H 'Authorization: Bearer eyJhbGciOiJSUzI1NiJ9.e30.assinatura-falsa' \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-forjado" --data "${pedido_smoke_body}")" 401
expect "o token da pessoa (painel) não abre a rota de eventos" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${access_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-painel" --data "${pedido_smoke_body}")" 403
expect "sem Idempotency-Key o evento responde 400" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" --data "${pedido_smoke_body}")" 400
expect "um campo desconhecido responde 422 com o nome do campo" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-campo" \
    --data '{"title":"Pedido smoke","owner":"x"}')" 422
expect "o campo recusado aparece na lista de campos do erro" \
  "$(jq -r '.error.fields[]?.name' "${body}")" owner
expect "a recusa de carga aparece nas recepções como REJECTED" \
  "$(call_api GET "${inbound_path}/${entry_id}/receptions" >/dev/null; jq -r '[.items[] | select(.outcome == "REJECTED")] | length' "${body}")" 1

expect "o evento válido responde 202 com o recibo" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-1" \
    --data '{"title":"Pedido smoke","description":"Vindo de fora"}')" 202
receipt_message_id="$(jq -r .messageId "${body}")"
if wait_until card_count 1; then
  ok "o cartão chega à coluna A fazer do quadro"
else
  fail "o cartão não apareceu no quadro em 90 s"
fi
expect "a repetição com a mesma chave responde 202 com o mesmo recibo" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-1" \
    --data '{"title":"Pedido smoke","description":"Vindo de fora"}')" 202
expect "a repetição devolve o mesmo id de mensagem" "$(jq -r .messageId "${body}")" "${receipt_message_id}"
expect "a repetição não cria um segundo cartão" "$(card_count)" 1
expect "a mesma chave com outra carga responde 409" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-1" \
    --data '{"title":"Outro pedido"}')" 409

expect "criar a integração de outro cliente responde 201" \
  "$(send_api_json POST "${inbound_path}" other "{\"name\":\"Outra entrada\",\"kind\":\"CREATE_CARD\",\"target\":{\"boardId\":\"${board_id}\",\"columnId\":\"${todo_column}\"},\"enabled\":true}")" 201
other_client_id="$(jq -r .clientId "${body}")"
other_token="$(machine_token "${other_client_id}" "$(jq -r .clientSecret "${body}")")"
expect "o token de outra integração não entra pela rota desta" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${other_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-outro" --data "${pedido_smoke_body}")" 403

expect "criar a integração desligada responde 201" \
  "$(send_api_json POST "${inbound_path}" off "{\"name\":\"Entrada desligada\",\"kind\":\"CREATE_CARD\",\"target\":{\"boardId\":\"${board_id}\",\"columnId\":\"${todo_column}\"},\"enabled\":false}")" 201
off_id="$(jq -r .id "${body}")"
off_client_id="$(jq -r .clientId "${body}")"
off_token="$(machine_token "${off_client_id}" "$(jq -r .clientSecret "${body}")")"
expect "a integração desligada recusa o evento" \
  "$(request POST "${api_url}${inbound_path}/${off_id}/events" -H "Authorization: Bearer ${off_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-desligada" --data "${pedido_smoke_body}")" 403

expect "criar a integração de sinal para uma execução responde 201" \
  "$(send_api_json POST "${inbound_path}" signal-run-entry '{"name":"Sinal de execução","kind":"SIGNAL_RUN","enabled":true}')" 201
signal_entry_id="$(jq -r .id "${body}")"
signal_entry_client_id="$(jq -r .clientId "${body}")"
signal_entry_token="$(machine_token "${signal_entry_client_id}" "$(jq -r .clientSecret "${body}")")"
expect "um sinal para execução inexistente responde 202" \
  "$(request POST "${api_url}${inbound_path}/${signal_entry_id}/events" -H "Authorization: Bearer ${signal_entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-execucao" \
    --data '{"runId":"execucao-inexistente-smoke","eventName":"aprovado"}')" 202
if wait_until pending_outbox_count 0; then
  ok "a outbox do workspace foi publicada no barramento (nenhum item pendente)"
else
  fail "itens da outbox ainda pendentes depois de 90 s"
fi

expect "revogar a integração do cartão responde 204" \
  "$(call_api DELETE "${inbound_path}/${entry_id}" -H "If-Match: \"${entry_revision}\"" \
    -H "Idempotency-Key: smoke-${run_id}-entry-revoke")" 204
expect "o token antigo é recusado depois da revogação" \
  "$(request POST "${events_url}" -H "Authorization: Bearer ${entry_token}" \
    -H "${json_content_type}" -H "Idempotency-Key: evt-${run_id}-revogado" --data "${pedido_smoke_body}")" 403

for client in "${other_client_id:-}" "${off_client_id:-}" "${signal_entry_client_id:-}"; do
  if [[ -n "${client}" && "${client}" != null ]]; then
    aws_local cognito-idp delete-user-pool-client --user-pool-id "${pool_id}" --client-id "${client}" >/dev/null 2>&1 || true
  fi
done

if (( failed )); then
  printf '\nSmoke do integration com falhas.\n'
  exit 1
fi
printf '\nSmoke do integration passou.\n'

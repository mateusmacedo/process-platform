#!/bin/bash
# Runtime próprio (provided.al2023) das Lambdas da sonda. Por padrão escreve cada
# evento numa linha do log, com o prefixo PROBE_EVENT, e responde statusCode 200;
# com PROBE_MODE=authorizer, libera só o pedido que traz o bilhete probe-ok.
set -euo pipefail

readonly RUNTIME_API="http://${AWS_LAMBDA_RUNTIME_API}/2018-06-01/runtime/invocation"
readonly ACCEPTED_TICKET='"ticket" *: *"probe-ok"'

authorizer_response() {
  local event="$1" effect="Deny"
  if [[ "$event" =~ $ACCEPTED_TICKET ]]; then
    effect="Allow"
  fi
  printf '{"principalId":"probe","policyDocument":{"Version":"2012-10-17","Statement":[{"Action":"execute-api:Invoke","Effect":"%s","Resource":"*"}]}}' "$effect"
}

response_for() {
  local event="$1"
  if [[ "${PROBE_MODE:-recorder}" == "authorizer" ]]; then
    authorizer_response "$event"
  else
    printf '{"statusCode":200}'
  fi
}

# A última linha da resposta é o ID da requisição, lido do cabeçalho pelo curl.
handle_next_event() {
  local response event request_id
  response=$(curl -sS -w '\n%header{lambda-runtime-aws-request-id}' "${RUNTIME_API}/next")
  request_id="${response##*$'\n'}"
  event="${response%$'\n'*}"
  printf 'PROBE_EVENT %s\n' "$(tr -d '\n' <<<"$event")"
  curl -sS -X POST "${RUNTIME_API}/${request_id}/response" -d "$(response_for "$event")" >/dev/null
}

while true; do
  handle_next_event
done

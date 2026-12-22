#!/usr/bin/env bash
# Prova no Floci a parte do Cognito da entrada externa (ADR 0048, decisão 2):
# client criado na execução, token client_credentials, client_id distinto e
# revogação. Não prova a rota nem a checagem por pedido. Uso: [escopo]
# WHY: só os clients criados aqui são apagados (trap); segredo e token não vão à
# saída, e as credenciais seguem ao curl por stdin, fora da linha de comando.
set -euo pipefail

readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly resource_server="process-platform-services"
readonly scope_name="${1:-integrations.ingest}"
readonly full_scope="${resource_server}/${scope_name}"
readonly prefix="/process-platform/local/${region}"
readonly run_id="prove-runtime-$(date +%s)-$$"
readonly work_dir="$(mktemp -d)"

export AWS_ACCESS_KEY_ID="${AWS_ACCESS_KEY_ID:-test}"
export AWS_SECRET_ACCESS_KEY="${AWS_SECRET_ACCESS_KEY:-test}"
export AWS_DEFAULT_REGION="${region}"
export AWS_PAGER=""

readonly required_commands=(aws jq curl base64 trash)
created_client_ids=()
failures=0

for command_name in "${required_commands[@]}"; do
  if ! command -v "${command_name}" >/dev/null; then
    printf 'fail: comando ausente: %s\n' "${command_name}" >&2
    exit 1
  fi
done

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local name="$1"
  aws_local ssm get-parameter --name "${prefix}/${name}" --query Parameter.Value --output text
}

cleanup() {
  local client_id
  for client_id in ${created_client_ids[@]+"${created_client_ids[@]}"}; do
    aws_local cognito-idp delete-user-pool-client --user-pool-id "${pool_id}" \
      --client-id "${client_id}" >/dev/null 2>&1 || true
  done
  trash "${work_dir}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

report() {
  local description="$1"
  shift
  if "$@"; then
    printf 'ok: %s\n' "${description}"
  else
    printf 'fail: %s\n' "${description}"
    failures=$((failures + 1))
  fi
}

is_true() {
  local value="$1"
  [[ "${value}" = "true" ]]
}

contains_word() {
  local haystack="$1" needle="$2"
  case " ${haystack} " in
    *" ${needle} "*) return 0 ;;
    *) return 1 ;;
  esac
}

decode_segment() {
  local part="$1"
  part="${part//-/+}"
  part="${part//_/\/}"
  while (( ${#part} % 4 != 0 )); do
    part="${part}="
  done
  printf '%s' "${part}" | base64 -d
}

token_segment() {
  local response_file="$1" index="$2"
  jq -r .access_token "${response_file}" | cut -d. -f"${index}"
}

token_request() {
  local client_id="$1" client_secret="$2" response_file="$3"
  printf 'user = "%s:%s"\n' "${client_id}" "${client_secret}" \
    | curl -s -m 10 -K - -o "${response_file}" -w '%{http_code}' \
      -d grant_type=client_credentials -d "scope=${full_scope}" \
      "${oauth_base_url}/oauth2/token"
}

create_client() {
  local label="$1" json
  json="$(aws_local cognito-idp create-user-pool-client --user-pool-id "${pool_id}" \
    --client-name "${run_id}-${label}" --generate-secret \
    --allowed-o-auth-flows client_credentials --allowed-o-auth-flows-user-pool-client \
    --allowed-o-auth-scopes "${full_scope}" --query UserPoolClient)"
  new_client_id="$(jq -r .ClientId <<<"${json}")"
  new_client_secret="$(jq -r .ClientSecret <<<"${json}")"
  created_client_ids+=("${new_client_id}")
}

delete_client() {
  local client_id="$1"
  aws_local cognito-idp delete-user-pool-client --user-pool-id "${pool_id}" \
    --client-id "${client_id}" >/dev/null
}

claim_is() {
  local response_file="$1" claim="$2" expected="$3" value
  value="$(decode_segment "$(token_segment "${response_file}" 2)" | jq -r --arg claim "${claim}" '.[$claim] // empty')"
  [[ "${value}" = "${expected}" ]]
}

claim_has_scope() {
  local response_file="$1" value
  value="$(decode_segment "$(token_segment "${response_file}" 2)" | jq -r '.scope // empty')"
  contains_word "${value}" "${full_scope}"
}

token_not_expired() {
  local response_file="$1" exp now
  exp="$(decode_segment "$(token_segment "${response_file}" 2)" | jq -r .exp)"
  now="$(date +%s)"
  [[ "${exp}" -gt "${now}" ]]
}

token_key_in_jwks() {
  local response_file="$1" kid
  kid="$(decode_segment "$(token_segment "${response_file}" 1)" | jq -r .kid)"
  jq -e --arg kid "${kid}" '.keys[] | select(.kid == $kid)' "${work_dir}/jwks.json" >/dev/null
}

readonly pool_id="$(ssm_value platform/cognito-user-pool/id)"
readonly issuer="$(ssm_value platform/cognito-user-pool/issuer)"
readonly jwks_uri="$(ssm_value platform/cognito-user-pool/jwks-uri)"
readonly oauth_base_url="$(ssm_value platform/cognito-user-pool/oauth-base-url)"
curl -s -m 10 -o "${work_dir}/jwks.json" "${jwks_uri}"

scope_names="$(aws_local cognito-idp describe-resource-server --user-pool-id "${pool_id}" \
  --identifier "${resource_server}" | jq -r '[.ResourceServer.Scopes[].ScopeName] | join(" ")')"
report "o escopo ${full_scope} existe no servidor de recursos" contains_word "${scope_names}" "${scope_name}"

create_client a
client_a_id="${new_client_id}"
client_a_secret="${new_client_secret}"
report "o client A é criado pela API, com segredo e fluxo client_credentials" \
  [ -n "${client_a_secret}" ]

status_a="$(token_request "${client_a_id}" "${client_a_secret}" "${work_dir}/token-a.json")"
report "o client A obtém token client_credentials (http=${status_a})" [ "${status_a}" = "200" ]
if [[ "${status_a}" = "200" ]]; then
  report "o token do client A traz iss do pool" claim_is "${work_dir}/token-a.json" iss "${issuer}"
  report "o token do client A traz client_id = o client A" claim_is "${work_dir}/token-a.json" client_id "${client_a_id}"
  report "o token do client A traz token_use = access" claim_is "${work_dir}/token-a.json" token_use access
  report "o token do client A traz o escopo ${full_scope}" claim_has_scope "${work_dir}/token-a.json"
  report "o token do client A tem exp no futuro" token_not_expired "${work_dir}/token-a.json"
fi

create_client b
client_b_id="${new_client_id}"
client_b_secret="${new_client_secret}"
report "dois clients criados em tempo de execução têm client_id diferentes" \
  [ "${client_a_id}" != "${client_b_id}" ]

status_b="$(token_request "${client_b_id}" "${client_b_secret}" "${work_dir}/token-b.json")"
report "o client B obtém token client_credentials (http=${status_b})" [ "${status_b}" = "200" ]
if [[ "${status_b}" = "200" ]]; then
  report "o token do client B traz client_id = o client B" claim_is "${work_dir}/token-b.json" client_id "${client_b_id}"
fi

delete_client "${client_a_id}"
status_a_after="$(token_request "${client_a_id}" "${client_a_secret}" "${work_dir}/token-a-after.json")"
report "depois do delete, pedido novo do client A é recusado (http=${status_a_after})" \
  [ "${status_a_after}" != "200" ]

status_b_after="$(token_request "${client_b_id}" "${client_b_secret}" "${work_dir}/token-b-after.json")"
report "o client B, não apagado, segue obtendo token (http=${status_b_after})" [ "${status_b_after}" = "200" ]

if [[ "${status_a}" = "200" ]]; then
  report "o token emitido ao client A antes do delete segue com exp no futuro" \
    token_not_expired "${work_dir}/token-a.json"
  report "o token emitido ao client A antes do delete tem a chave que o assinou no JWKS" \
    token_key_in_jwks "${work_dir}/token-a.json"
fi

delete_client "${client_b_id}"

if [[ "${failures}" -gt 0 ]]; then
  printf 'fail: %s verificação(ões) falharam\n' "${failures}"
  exit 1
fi
printf 'ok: todas as verificações passaram (%s)\n' "${run_id}"

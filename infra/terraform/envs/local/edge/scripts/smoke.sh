#!/usr/bin/env bash
# Confere a borda do painel no Floci: a tela, a sessão e a API passam por ela sem
# cache público; os arquivos estáticos saem do bucket, com cache longo; e o
# balanceador recusa quem não passa por ela, no endereço direto e no listener da
# origem.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
repo_root="$(git -C "${env_dir}" rev-parse --show-toplevel)"
export TF_DATA_DIR="${repo_root}/tmp/terraform/infra-local-edge"
export AWS_ENDPOINT_URL="${AWS_ENDPOINT_URL:-http://localhost:4566}" AWS_REGION=us-east-1
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER=""

fail() {
  echo "$*" >&2
  exit 1
}

contract_value() {
  local parameter="$1"
  aws ssm get-parameter --name "/process-platform/local/${AWS_REGION}/${parameter}" --query Parameter.Value --output text
}

panel_url="$(terraform -chdir="${env_dir}" output -raw panel_url)"
origin_protocol="$(terraform -chdir="${env_dir}" output -raw origin_protocol)"
origin_port="$(terraform -chdir="${env_dir}" output -raw origin_port)"
direct_url="$(contract_value backoffice/panel/base-url)"
version="$(contract_value backoffice/panel-release/image-tag)"
bucket="$(contract_value backoffice/static-bucket/name)"
readonly panel_url origin_protocol origin_port direct_url version bucket

# WHY: o certificado é o autoassinado do L1; aqui se confere o caminho, e não a
# cadeia de confiança.
ask() {
  curl -ksS --max-time 60 "$@" || true
}

expect_status() {
  local expected="$1" what="$2" received
  shift 2
  received="$(ask -o /dev/null -w '%{http_code}' "$@")"
  [[ "${received}" == "${expected}" ]] || fail "${what}: esperava ${expected}, recebeu ${received}."
  echo "ok: ${what} (${expected})"
}

header_of() {
  local name="$1" url="$2"
  ask -o /dev/null -w "%header{${name}}" "${url}"
}

expect_no_public_cache() {
  local what="$1" url="$2" policy
  policy="$(header_of cache-control "${url}")"
  [[ "${policy}" == *no-store* && "${policy}" != *public* && "${policy}" != *s-maxage* ]] ||
    fail "${what} saiu com cache que a borda poderia guardar: '${policy}'."
  echo "ok: ${what} sem cache público"
}

# WHY: o painel também serve estes arquivos, então o 200 não diz de onde vieram.
# O ETag do bucket só aparece na resposta quando ela saiu dele.
expect_from_bucket() {
  local path="$1" stored served
  stored="$(aws s3api head-object --bucket "${bucket}" --key "${path#/}" --query ETag --output text)"
  served="$(header_of etag "${panel_url}${path}")"
  [[ -n "${served}" && "${served}" == "${stored}" ]] ||
    fail "${path} não saiu do bucket: ETag '${served}', e o do bucket é '${stored}'."
  echo "ok: ${path} saiu do bucket"
}

PANEL_URL="${panel_url}" PANEL_VERSION="${version}" PANEL_TIMEOUT_SECONDS="${SMOKE_TIMEOUT_SECONDS:-120}" \
  bash "${env_dir}/../backoffice/scripts/wait-for-panel.sh"

redirect="$(ask -o /dev/null -w '%{http_code} %{redirect_url}' "${panel_url}/quadro")"
[[ "${redirect}" == "307 ${panel_url}/entrar?returnTo=%2Fquadro" ]] ||
  fail "Quem chega sem sessão deveria ir para ${panel_url}/entrar, e a resposta foi: ${redirect}."
echo "ok: sem sessão, /quadro leva a ${panel_url}/entrar"

expect_status 401 "sessão, pela borda" "${panel_url}/auth/session"
expect_status 401 "API do painel, pela borda" "${panel_url}/panel-api/v1/workspaces/smoke/boards"
expect_no_public_cache "a tela de entrada" "${panel_url}/entrar"
expect_no_public_cache "a sessão" "${panel_url}/auth/session"
expect_no_public_cache "a API do painel" "${panel_url}/panel-api/v1/workspaces/smoke/boards"

page="$(ask "${panel_url}/entrar")"
[[ "${page}" =~ /_next/static/[^\"\\?]+\.js ]] || fail "A tela de entrada não cita nenhum arquivo de /_next/static."
readonly script_path="${BASH_REMATCH[0]}"
expect_from_bucket "${script_path}"
expect_from_bucket "/favicon.ico"
[[ "$(header_of cache-control "${panel_url}${script_path}")" == *immutable* ]] || fail "${script_path} saiu sem o cache longo."
[[ "$(header_of x-content-type-options "${panel_url}${script_path}")" == nosniff ]] || fail "${script_path} saiu sem os cabeçalhos de segurança."
echo "ok: ${script_path} com cache longo e cabeçalhos de segurança"

expect_status 403 "endereço direto do painel" "${direct_url}/entrar"
expect_status 403 "endereço direto da sessão" "${direct_url}/auth/session"

# NOTE: a porta da origem não é publicada no host; chega-se a ela pelo endereço
# do container do Floci na rede do Docker.
floci="$(docker ps --quiet --filter 'label=com.docker.compose.project=process-platform-infra-local' --filter 'label=com.docker.compose.service=floci')"
floci_address="$(docker inspect --format '{{range .NetworkSettings.Networks}}{{println .IPAddress}}{{end}}' "${floci}" | head -1)"
readonly floci floci_address
readonly origin_url="${origin_protocol}://${floci_address}:${origin_port}"
expect_status 403 "origem sem o cabeçalho da borda" "${origin_url}/entrar"
expect_status 403 "origem com o cabeçalho errado" -H 'X-Origin-Verify: errado' "${origin_url}/entrar"

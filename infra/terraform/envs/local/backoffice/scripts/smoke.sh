#!/usr/bin/env bash
# Confere o painel no Floci (ADR 0050), no modo que está no ar, pelo nome da
# borda, que responde com ela ou sem ela: a tela de entrada responde em toda
# requisição e, na produção, sempre com a versão registrada; quem chega sem
# sessão vai para /entrar no mesmo endereço; e as rotas do BFF chegam direto a
# ele. No modo de desenvolvimento, a primeira compilação demora; o script espera
# até o prazo.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
repo_root="$(git -C "${env_dir}" rev-parse --show-toplevel)"
export TF_DATA_DIR="${repo_root}/tmp/terraform/infra-local-backoffice"

readonly other_origin="https://outro-site.example.com"

mode="$(terraform -chdir="${env_dir}" output -raw panel_mode)"
version="$(terraform -chdir="${env_dir}" output -raw panel_image_tag)"
panel_url="${PANEL_URL:-$(terraform -chdir="${env_dir}" output -raw panel_check_url)}"
readonly mode version panel_url

fail() {
  echo "$*" >&2
  exit 1
}

# WHY: o certificado do listener é o autoassinado de localhost do L1; o smoke
# confere o caminho, e não a cadeia de confiança.
ask() {
  curl -ksS --max-time 60 "$@" || true
}

status_of() {
  ask -o /dev/null -w '%{http_code}' "$@"
}

expect_status() {
  local expected="$1" what="$2" received
  shift 2
  received="$(status_of "$@")"
  [[ "${received}" == "${expected}" ]] || fail "${what}: esperava ${expected}, recebeu ${received}."
  echo "ok: ${what} (${expected})"
}

served_version=""
if [[ "${mode}" == "production" ]]; then
  served_version="${version}"
fi
PANEL_URL="${panel_url}" PANEL_VERSION="${served_version}" PANEL_TIMEOUT_SECONDS="${SMOKE_TIMEOUT_SECONDS:-300}" \
  bash "${env_dir}/scripts/wait-for-panel.sh"

redirect="$(ask -o /dev/null -w '%{http_code} %{redirect_url}' "${panel_url}/quadro")"
[[ "${redirect}" == "307 ${panel_url}/entrar?returnTo=%2Fquadro" ]] ||
  fail "Quem chega sem sessão deveria ir para ${panel_url}/entrar, e a resposta foi: ${redirect}."
echo "ok: sem sessão, /quadro leva a ${panel_url}/entrar"

expect_status 401 "sessão, pelo BFF" "${panel_url}/auth/session"
expect_status 401 "acesso, pelo BFF" "${panel_url}/access/me"
expect_status 401 "API do painel, pelo BFF" "${panel_url}/panel-api/v1/workspaces/smoke/boards"

readonly empty_sign_in=(-X POST -H 'Content-Type: application/json' -d '{}' "${panel_url}/auth/sign-in")
expect_status 400 "entrar sem os campos, da origem do painel" -H "Origin: ${panel_url}" "${empty_sign_in[@]}"
expect_status 403 "entrar a partir de outro site" -H "Origin: ${other_origin}" -H 'Sec-Fetch-Site: cross-site' "${empty_sign_in[@]}"

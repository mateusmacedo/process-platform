#!/usr/bin/env bash
# Smoke test do BFF no modo HTTP contra o Cognito do Floci: entrar pelo fluxo
# de código com PKCE, ler a sessão com a autorização do access, renovar e sair.
#
# NOTE: o script faz o papel do navegador com um pote de cookies. O retorno do
# login está cadastrado para o endereço do painel, então a chamada ao
# /auth/callback do BFF é feita aqui, com o código que o provedor devolveu.
# Cria um usuário descartável e o apaga no fim.
set -euo pipefail

cd "$(dirname "$0")/.."
source scripts/local-env.sh
export PORT="${SMOKE_PORT:-4021}"

readonly bff="http://localhost:${PORT}"
readonly work_dir="$(mktemp -d)"
readonly jar="${work_dir}/cookies.txt"
readonly email="bff-smoke.$(date +%s).$$@example.com"
readonly password='Smoke-Senha-12345'
readonly pool_id="$(contract_value platform/cognito-user-pool/id)"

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

cleanup() {
  [[ -n "${bff_pid:-}" ]] && kill "${bff_pid}" 2>/dev/null
  aws cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
  [[ "${failed}" == 0 ]] || cat "${work_dir}/bff.log"
}
trap cleanup EXIT

status_of() {
  curl -sS -o "${work_dir}/body" -w '%{http_code}' -b "${jar}" -c "${jar}" "$@"
}

redirect_of() {
  curl -sS -o /dev/null -D - -b "${jar}" -c "${jar}" "$@" | tr -d '\r' | sed -n 's/^[Ll]ocation: //p'
}

wait_until_ready() {
  local attempt
  for ((attempt = 1; attempt <= 50; attempt++)); do
    if [[ "$(curl -s -o /dev/null -w '%{http_code}' "${bff}/health")" == 204 ]]; then
      return 0
    fi
    sleep 0.2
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

go build -o "${work_dir}/backoffice-bff" ./cmd/backoffice-bff
"${work_dir}/backoffice-bff" >"${work_dir}/bff.log" 2>&1 &
bff_pid=$!
wait_until_ready || { fail "o BFF não subiu em ${bff}"; exit 1; }

aws cognito-idp admin-create-user --user-pool-id "${pool_id}" --username "${email}" --message-action SUPPRESS \
  --user-attributes Name=email,Value="${email}" Name=email_verified,Value=true Name=name,Value='BFF Smoke' >/dev/null
aws cognito-idp admin-set-user-password --user-pool-id "${pool_id}" --username "${email}" \
  --password "${password}" --permanent
aws cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins

expect "sem sessão, /auth/session responde 401" "$(status_of "${bff}/auth/session")" 401

authorize_url="$(redirect_of "${bff}/auth/login?returnTo=/quadro")"
expect "/auth/login manda para o provedor" "${authorize_url%%\?*}" "${AWS_ENDPOINT_URL}/cognito-idp/oauth2/authorize"

panel_callback="$(sign_in_at_provider "${authorize_url}")"
expect "o provedor volta para o painel" "${panel_callback%%\?*}" "${PUBLIC_BASE_URL}/auth/callback"

after_login="$(redirect_of "${bff}/auth/callback?${panel_callback#*\?}")"
expect "/auth/callback volta para o destino pedido" "${after_login}" "${PUBLIC_BASE_URL}/quadro"

expect "com sessão, /auth/session responde 200" "$(status_of "${bff}/auth/session")" 200
expect "a sessão é da pessoa que entrou" "$(jq -r .user.email "${work_dir}/body")" "${email}"
expect "o nome exibido vem do provedor" "$(jq -r .user.displayName "${work_dir}/body")" "BFF Smoke"
expect "a administração da plataforma vem do access" "$(jq -r .platformAdmin "${work_dir}/body")" true
expect "a sessão traz a lista de workspaces" "$(jq -r '.workspaces | type' "${work_dir}/body")" array

replay="$(redirect_of "${bff}/auth/callback?${panel_callback#*\?}")"
expect "o mesmo retorno não vale duas vezes" "${replay}" "${PUBLIC_BASE_URL}/entrar?erro=invalido"

cp "${jar}" "${work_dir}/before-logout.txt"
sed -i '/\tbo_id\t/d' "${jar}"
expect "sem o ID token, a sessão é renovada" "$(status_of "${bff}/auth/session")" 200
expect "a renovação regrava o cookie do ID token" "$(grep -c $'\tbo_id\t' "${jar}")" 1

expect "sair pedido por outro site é recusado" "$(status_of -X POST -H 'Sec-Fetch-Site: cross-site' "${bff}/auth/logout")" 403
expect "sair pelo painel responde 200" "$(status_of -X POST -H "Origin: ${PUBLIC_BASE_URL}" "${bff}/auth/logout")" 200
logout_url="$(jq -r .logoutUrl "${work_dir}/body")"
expect "o sair devolve o endereço do provedor" "${logout_url%%\?*}" "${OIDC_LOGOUT_URL}"
expect "depois de sair, /auth/session responde 401" "$(status_of "${bff}/auth/session")" 401

cp "${work_dir}/before-logout.txt" "${jar}"
sed -i '/\tbo_id\t/d' "${jar}"
expect "o refresh token antigo foi revogado" "$(status_of "${bff}/auth/session")" 401

exit "${failed}"

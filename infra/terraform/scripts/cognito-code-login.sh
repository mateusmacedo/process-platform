#!/usr/bin/env bash
# Faz o login de uma pessoa no Cognito do Floci pelo fluxo de código com PKCE,
# como o BFF faz (ADR 0021), e imprime a resposta do endereço de token (JSON com
# access_token, id_token e refresh_token). Sai com erro se o provedor recusar.
#
# Uso: cognito-code-login.sh <e-mail> <senha>
set -euo pipefail

readonly email="$1"
readonly password="$2"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
readonly prefix="/process-platform/local/${region}"

export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

ssm_value() {
  local name="$1"
  aws_local ssm get-parameter --name "${prefix}/${name}" --query Parameter.Value --output text
}

readonly client_id="$(ssm_value backoffice/cognito-client/id)"
readonly oauth_base_url="$(ssm_value platform/cognito-user-pool/oauth-base-url)"
readonly redirect_uri="$(ssm_value backoffice/panel/base-url)/auth/callback"
readonly client_secret="$(aws_local secretsmanager get-secret-value \
  --secret-id "$(ssm_value backoffice/cognito-client/secret-arn)" \
  --query SecretString --output text | jq -r .client_secret)"

readonly work_dir="$(mktemp -d)"
readonly jar="${work_dir}/cookies.txt"
readonly login_page="${work_dir}/login.html"

location_of() {
  curl -sS -o /dev/null -D - -b "${jar}" -c "${jar}" "$@" | tr -d '\r' | sed -n 's/^[Ll]ocation: //p'
}

form_field() {
  local name="$1"
  grep -o -E "<input type=\"hidden\" name=\"${name}\" value=\"[^\"]*\"" "${login_page}" | sed -E 's/.*value="([^"]*)"/\1/'
}

readonly verifier="$(openssl rand -hex 32)"
readonly challenge="$(printf '%s' "${verifier}" | openssl dgst -sha256 -binary | base64 | tr '+/' '-_' | tr -d '=')"

login_path="$(location_of --get --data-urlencode response_type=code --data-urlencode "client_id=${client_id}" \
  --data-urlencode "redirect_uri=${redirect_uri}" --data-urlencode 'scope=openid email profile' \
  --data-urlencode state=smoke --data-urlencode "code_challenge=${challenge}" \
  --data-urlencode code_challenge_method=S256 "${oauth_base_url}/oauth2/authorize")"
curl -sS -b "${jar}" -c "${jar}" -o "${login_page}" "${endpoint}${login_path}"

form=()
for field in _csrf response_type client_id redirect_uri scope state code_challenge code_challenge_method; do
  form+=(--data-urlencode "${field}=$(form_field "${field}")")
done
callback="$(location_of "${form[@]}" --data-urlencode "username=${email}" \
  --data-urlencode "password=${password}" "${oauth_base_url}/login")"
code="$(sed -n 's/.*[?&]code=\([^&]*\).*/\1/p' <<<"${callback}")"
[[ -n "${code}" ]] || exit 1

curl -fsS -u "${client_id}:${client_secret}" -d grant_type=authorization_code -d "code=${code}" \
  --data-urlencode "redirect_uri=${redirect_uri}" -d "code_verifier=${verifier}" "${oauth_base_url}/oauth2/token"

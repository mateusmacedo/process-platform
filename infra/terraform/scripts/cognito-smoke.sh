#!/usr/bin/env bash
# Smoke test do Cognito da plataforma (L1) no Floci, pelo contrato do SSM:
# cadastro, código de confirmação, login com usuário e senha, grupos,
# assinatura do JWT pelo JWKS, renovação e revogação, e os fluxos que o client do
# painel aceita. Cria um usuário descartável e o apaga no fim.
set -euo pipefail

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

failed=0
ok() { printf 'ok     %s\n' "$1"; }
fail() {
  printf 'FALHA  %s\n' "$1"
  failed=1
}

pool_id="$(ssm_value platform/cognito-user-pool/id)"
issuer="$(ssm_value platform/cognito-user-pool/issuer)"
jwks_uri="$(ssm_value platform/cognito-user-pool/jwks-uri)"
client_id="$(ssm_value backoffice/cognito-client/id)"
secret_arn="$(ssm_value backoffice/cognito-client/secret-arn)"
client_secret="$(aws_local secretsmanager get-secret-value --secret-id "${secret_arn}" \
  --query SecretString --output text | jq -r .client_secret)"

readonly email="smoke.$(date +%s).$$@example.com"
readonly password='Smoke-Senha-123'

# NOTE: o cliente é confidencial; toda chamada pública leva o SECRET_HASH.
secret_hash() {
  printf '%s' "${email}${client_id}" | openssl dgst -sha256 -hmac "${client_secret}" -binary | base64
}

cleanup() {
  aws_local cognito-idp admin-delete-user --user-pool-id "${pool_id}" --username "${email}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# WHY: o Floci entrega os e-mails do Cognito na caixa local do SES
# (/_aws/ses); é de lá que sai o código que a pessoa receberia.
latest_code() {
  curl -fsS "${endpoint}/_aws/ses" |
    jq -r --arg to "${email}" '[.messages[] | select(.Destination.ToAddresses | index($to))] | last | .Body.text_part // ""' |
    grep -oE '[0-9]{6}' | tail -1
}

# WHY: o login é o do BFF (ADR 0021): usuário e senha pela API de administração.
# Devolve os tokens, ou falha se o provedor recusar.
password_login() {
  bash "$(dirname "$0")/cognito-password-login.sh" "${email}" "${password}"
}

claim() {
  local token="$1"
  local name="$2"
  cut -d. -f2 <<<"${token}" | node -e '
    const payload = JSON.parse(Buffer.from(require("node:fs").readFileSync(0, "utf8").trim(), "base64url"));
    const value = payload[process.argv[1]];
    console.log(typeof value === "string" ? value : JSON.stringify(value ?? null));
  ' "${name}"
}

aws_local cognito-idp sign-up --client-id "${client_id}" --secret-hash "$(secret_hash)" \
  --username "${email}" --password "${password}" \
  --user-attributes Name=name,Value='Smoke Test' >/dev/null
ok "cadastro de ${email}"

if password_login >/dev/null 2>&1; then
  fail "login antes da confirmação deveria ser recusado"
else
  ok "login recusado antes da confirmação"
fi

code="$(latest_code)"
if [[ -z "${code}" ]]; then
  fail "código de confirmação não chegou na caixa do SES"
  exit 1
fi
aws_local cognito-idp confirm-sign-up --client-id "${client_id}" --secret-hash "$(secret_hash)" \
  --username "${email}" --confirmation-code "${code}" >/dev/null
ok "confirmação com o código do e-mail"

aws_local cognito-idp admin-add-user-to-group --user-pool-id "${pool_id}" --username "${email}" \
  --group-name platform-admins
auth="$(password_login)"
access_token="$(jq -r .access_token <<<"${auth}")"
refresh_token="$(jq -r .refresh_token <<<"${auth}")"
ok "login com usuário e senha"

expect_claim() {
  local name="$1"
  local expected="$2"
  local actual
  actual="$(claim "${access_token}" "${name}")"
  if [[ "${actual}" == "${expected}" ]]; then
    ok "claim ${name}=${expected}"
  else
    fail "claim ${name}: esperado ${expected}, veio ${actual}"
  fi
}

expect_claim iss "${issuer}"
expect_claim client_id "${client_id}"
expect_claim token_use access
expect_claim cognito:groups '["platform-admins"]'

jwks="$(curl -fsS "${jwks_uri}")"
if node -e '
  const crypto = require("node:crypto");
  const [header, payload, signature] = process.argv[1].split(".");
  const { kid, alg } = JSON.parse(Buffer.from(header, "base64url"));
  const jwk = JSON.parse(process.argv[2]).keys.find((key) => key.kid === kid);
  if (!jwk || alg !== "RS256") process.exit(1);
  const key = crypto.createPublicKey({ key: jwk, format: "jwk" });
  const valid = crypto.verify("RSA-SHA256", Buffer.from(`${header}.${payload}`), key, Buffer.from(signature, "base64url"));
  process.exit(valid ? 0 : 1);
' "${access_token}" "${jwks}"; then
  ok "assinatura RS256 conferida pelo JWKS"
else
  fail "assinatura não confere com o JWKS"
fi

renewed="$(aws_local cognito-idp get-tokens-from-refresh-token --client-id "${client_id}" \
  --client-secret "${client_secret}" --refresh-token "${refresh_token}" |
  jq -r '.AuthenticationResult.AccessToken // empty')"
if [[ -n "${renewed}" ]]; then
  ok "renovação com o refresh token"
else
  fail "renovação com o refresh token"
fi

aws_local cognito-idp revoke-token --client-id "${client_id}" --client-secret "${client_secret}" \
  --token "${refresh_token}" >/dev/null
if aws_local cognito-idp get-user --access-token "${access_token}" >/dev/null 2>&1; then
  fail "access token deveria cair com a revogação do refresh"
else
  ok "revogação derruba a sessão"
fi

client_flows="$(aws_local cognito-idp describe-user-pool-client --user-pool-id "${pool_id}" \
  --client-id "${client_id}" |
  jq -c '.UserPoolClient | [(.ExplicitAuthFlows // [] | sort), (.AllowedOAuthFlows // [])]')"
if [[ "${client_flows}" == '[["ALLOW_ADMIN_USER_PASSWORD_AUTH","ALLOW_REFRESH_TOKEN_AUTH"],[]]' ]]; then
  ok "o client do painel só aceita senha pelo servidor e renovação"
else
  fail "fluxos do client do painel: ${client_flows}"
fi

exit "${failed}"

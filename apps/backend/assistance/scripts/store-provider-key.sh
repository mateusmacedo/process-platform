#!/usr/bin/env bash
# Grava no Secrets Manager do Floci a chave de um fornecedor de inferência:
#   bash apps/backend/assistance/scripts/store-provider-key.sh openai|anthropic
# WHY: a chave só é digitada no prompt escondido. Em argumento, variável
# exportada ou redirecionamento ela ficaria no histórico, na lista de processos
# ou num arquivo; por isso o roteiro recusa argumento a mais e entrada que não
# seja um terminal.
set -euo pipefail

readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly region="${AWS_REGION:-us-east-1}"
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION="${region}" AWS_PAGER=""

stop() {
  printf '%s\n' "$1" >&2
  exit 1
}

aws_local() {
  aws --endpoint-url "${endpoint}" "$@"
}

# WHY: as credenciais fictícias não protegem uma conta de verdade se o endereço
# do ambiente apontar para fora da máquina.
require_local_endpoint() {
  [[ "${endpoint}" =~ ^https?://(localhost|127\.0\.0\.1)(:[0-9]+)?/?$ ]] ||
    stop "Só grava no Floci desta máquina; o endereço configurado é ${endpoint}."
}

key_prefix_of() {
  local provider="$1"
  case "${provider}" in
    openai) printf 'sk-' ;;
    anthropic) printf 'sk-ant-' ;;
    *) stop 'Informe o fornecedor: openai ou anthropic.' ;;
  esac
}

require_secret() {
  local secret_id="$1"
  aws_local secretsmanager describe-secret --secret-id "${secret_id}" --query Name --output text >/dev/null 2>&1 ||
    stop "O segredo ${secret_id} não respondeu. Suba o Floci e aplique o env data do Terraform."
}

read_key() {
  local typed
  printf 'Cole a chave e tecle Enter (nada aparece na tela): ' >&2
  IFS= read -rs typed
  printf '\n' >&2
  printf '%s' "${typed//[[:space:]]/}"
}

[[ $# -eq 1 ]] || stop 'Uso: store-provider-key.sh openai|anthropic (a chave não entra no comando).'
prefix="$(key_prefix_of "$1")"
readonly prefix
readonly secret="process-platform/local/assistance/$1-api-key"

require_local_endpoint
[[ -t 0 ]] || stop 'Rode num terminal: a chave não é lida de arquivo nem de outro comando.'
require_secret "${secret}"

key="$(read_key)"
[[ "${key}" == "${prefix}"* ]] || stop "Isso não parece uma chave de API do fornecedor (começa com ${prefix}). Nada foi gravado."

version="$(printf '%s' "${key}" |
  aws_local secretsmanager put-secret-value --secret-id "${secret}" --secret-string file:///dev/stdin \
    --query VersionId --output text)"
unset key
printf 'Chave gravada em %s, versão %s.\n' "${secret}" "${version}"

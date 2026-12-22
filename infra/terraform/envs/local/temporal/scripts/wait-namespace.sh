#!/usr/bin/env bash
# Espera o namespace do Temporal e os atributos de busca existirem no servidor
# do ECS do Floci, entre o apply deste env e o do services: no Floci, a espera
# do serviço estável volta assim que a tarefa parte, antes de o container
# `namespace` terminar. O namespace vem do contrato (temporal/namespace/name).
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
readonly script_dir
repo_root="$(git -C "${script_dir}" rev-parse --show-toplevel)"
readonly repo_root
readonly region="${AWS_REGION:-us-east-1}"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly required_attributes="${TEMPORAL_REQUIRED_SEARCH_ATTRIBUTES:-workspaceId}"
readonly max_attempts="${TEMPORAL_WAIT_ATTEMPTS:-60}"
readonly delay_seconds=5

case "${endpoint}" in
http://localhost:* | http://127.0.0.1:*) ;;
*)
  echo "FALHA  endpoint '${endpoint}' não é o Floci local (esperado http://localhost:<porta>)" >&2
  exit 1
  ;;
esac

namespace="$(AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_SESSION_TOKEN="" AWS_PAGER="" \
  aws --cli-connect-timeout 5 --cli-read-timeout 30 --endpoint-url "${endpoint}" --region "${region}" \
  ssm get-parameter --name "/process-platform/local/${region}/temporal/namespace/name" \
  --query Parameter.Value --output text)"
readonly namespace

attributes_ready() {
  local listed attribute
  listed="$(TEMPORAL_NAMESPACE="${namespace}" bash "${repo_root}/infra/local/scripts/temporal-cli.sh" \
    operator search-attribute list 2>/dev/null)" || return 1
  for attribute in ${required_attributes}; do
    grep -qw -- "${attribute}" <<<"${listed}" || return 1
  done
}

attempt=1
until attributes_ready; do
  if ((attempt >= max_attempts)); then
    echo "FALHA  o namespace ${namespace} não ficou pronto (atributos: ${required_attributes}) em $((max_attempts * delay_seconds)) s" >&2
    exit 1
  fi
  attempt=$((attempt + 1))
  sleep "${delay_seconds}"
done

echo "ok     namespace ${namespace} pronto, com os atributos ${required_attributes} (tentativa ${attempt})"

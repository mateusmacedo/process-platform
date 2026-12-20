#!/usr/bin/env bash
# Variáveis do activity-worker no container local, no formato do
# `docker run --env-file` (NOME=valor por linha), lidas do contrato SSM do
# Floci. Quem chama é o `pnpm nx docker:run activity-worker`, pelo
# `tools/container/image.sh run --env-from`.
set -euo pipefail

readonly region="${AWS_REGION:-us-east-1}"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"

contract_value() {
  local contract_path="$1"
  AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER="" \
    aws --endpoint-url "${endpoint}" --region "${region}" ssm get-parameter \
    --name "/playground/local/${region}/${contract_path}" --query Parameter.Value --output text
}

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
temporal_address="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")"
temporal_namespace="$(contract_value temporal/namespace/name)"
table_name="$(contract_value activity-worker/table/name)"
secret_prefix="$(contract_value process/connections-secret-prefix/name)"
sender_address="$(contract_value platform/ses/sender-address)"

# WHY: na rede playground-floci, o Floci atende pelo nome do serviço do compose;
# o Temporal, pelo IP da tarefa do ECS (temporal-address.sh), porque o nome do
# contrato, no Cloud Map, só resolve pelo DNS da VPC. A
# lista de destinos internos do conector HTTP só existe aqui, no local, e o
# worker só a aceita com STAGE=local.
cat <<EOF
STAGE=local
AWS_ENDPOINT_URL=http://floci:4566
AWS_REGION=${region}
AWS_ACCESS_KEY_ID=test
AWS_SECRET_ACCESS_KEY=test
LOG_LEVEL=${LOG_LEVEL:-info}
TEMPORAL_ADDRESS=${temporal_address}
TEMPORAL_NAMESPACE=${temporal_namespace}
ACTIVITY_TABLE_NAME=${table_name}
CONNECTION_SECRET_PREFIX=${secret_prefix}
SES_SENDER_ADDRESS=${sender_address}
HTTP_PRIVATE_ALLOWLIST=${HTTP_PRIVATE_ALLOWLIST:-}
EOF

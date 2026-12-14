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

temporal_address="$(contract_value temporal/frontend/address)"
temporal_namespace="$(contract_value temporal/namespace/name)"
table_name="$(contract_value activity-worker/table/name)"
secret_prefix="$(contract_value process/connections-secret-prefix/name)"
sender_address="$(contract_value platform/ses/sender-address)"

# WHY: na rede playground-floci, o Floci e o Temporal atendem pelo nome do
# serviço do compose; o endereço do Temporal no contrato já é o da rede. A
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

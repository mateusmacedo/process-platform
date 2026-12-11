#!/usr/bin/env bash
# Variáveis do run-worker no `docker:run` (NOME=valor por linha), do SSM do Floci.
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
inbox_url="$(contract_value run/inbox-queue/url)"

# WHY: na rede playground-floci, o Floci e o Temporal atendem pelo nome do
# serviço do compose; o endereço do Temporal no contrato já é o da rede.
cat <<EOF
AWS_ENDPOINT_URL=http://floci:4566
AWS_REGION=${region}
AWS_ACCESS_KEY_ID=test
AWS_SECRET_ACCESS_KEY=test
LOG_LEVEL=${LOG_LEVEL:-INFO}
TEMPORAL_ADDRESS=${temporal_address}
TEMPORAL_NAMESPACE=${temporal_namespace}
RUN_INBOX_QUEUE_URL=${inbox_url}
RUN_INBOX_ENABLED=${RUN_INBOX_ENABLED:-true}
EOF

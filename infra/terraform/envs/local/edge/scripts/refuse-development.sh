#!/usr/bin/env bash
# Recusa a entrada do modo de desenvolvimento do painel com a borda no ar: ela só
# encaminha ao painel compilado, e o de desenvolvimento ficaria sem endereço.
# Quem usa: `pnpm nx dev backoffice`, antes de aplicar.
set -euo pipefail

export AWS_ENDPOINT_URL="${AWS_ENDPOINT_URL:-http://localhost:4566}" AWS_REGION=us-east-1
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER=""

readonly parameter="/process-platform/local/us-east-1/backoffice/edge-distribution/id"
distribution="$(aws ssm get-parameters --names "${parameter}" --query 'Parameters[0].Value' --output text)"

if [[ "${distribution}" != "None" ]]; then
  echo "A borda está no ar e só serve o painel compilado. Rode antes: pnpm nx run infra-local-edge:destroy" >&2
  exit 1
fi

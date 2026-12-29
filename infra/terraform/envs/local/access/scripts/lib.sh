# Funções comuns da conferência do access no ECS do Floci.
# shellcheck shell=bash

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
repo_root="$(git -C "${env_dir}" rev-parse --show-toplevel)"
readonly repo_root
export TF_DATA_DIR="${repo_root}/tmp/terraform/infra-local-access"

readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_PAGER=""
export AWS_DEFAULT_REGION="${AWS_REGION:-us-east-1}"
unset AWS_PROFILE AWS_SESSION_TOKEN

fail() {
  echo "FALHA  $*" >&2
  exit 1
}

aws_local() {
  aws --endpoint-url "${endpoint}" --output json "$@"
}

output_of() {
  local name="$1"
  terraform -chdir="${env_dir}" output -raw "${name}"
}

ssm_value() {
  local key="$1"
  aws_local ssm get-parameter --name "/process-platform/local/${AWS_DEFAULT_REGION}/${key}" --query Parameter.Value --output text
}

# WHY: 000 é a conexão que não se completou; o curl sai com erro, e o roteiro
# precisa contar o pedido em vez de parar. O limite é o dos serviços que
# consultam o access: o que passa dele também é perdido para eles.
status_of() {
  curl -sS --max-time 5 -o /dev/null -w '%{http_code}' "$@" 2>/dev/null || true
}

healthy_instances() {
  local arn="$1"
  aws_local elbv2 describe-target-health --target-group-arn "${arn}" |
    jq '[.TargetHealthDescriptions[] | select(.TargetHealth.State == "healthy")] | length'
}

readonly healthy_wait_seconds=120

# WHY: o Floci dá o serviço por estável quando a tarefa roda, antes de a saúde
# passar; na AWS, a aplicação já espera as instâncias saudáveis.
wait_for_healthy() {
  local arn="$1" minimum="$2" waited=0
  while ((waited < healthy_wait_seconds)); do
    (($(healthy_instances "${arn}") >= minimum)) && return 0
    sleep 3
    waited=$((waited + 3))
  done
  return 1
}

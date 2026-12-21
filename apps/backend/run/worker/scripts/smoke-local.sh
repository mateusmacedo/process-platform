#!/usr/bin/env bash
# Smoke test do run-worker no ar (a task do ECS do Floci, com HEALTH_URL): o
# health e um workflow de verificação executado do começo ao fim no Temporal
# local, pela CLI do infra/local/scripts/temporal-cli.sh.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly region="${AWS_REGION:-us-east-1}"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly namespace="${TEMPORAL_NAMESPACE:-playground-local}"
readonly task_queue=run-worker
token="smoke-$(date +%s)"
readonly token

failed=0
ok() { printf 'ok     %s\n' "$1"; }
fail() {
  printf 'FALHA  %s\n' "$1"
  failed=1
}

floci_aws() {
  AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_SESSION_TOKEN="" AWS_PAGER="" \
    aws --endpoint-url "${endpoint}" --region "${region}" --output text "$@"
}

# NOTE: sem HEALTH_URL, o health é o da tarefa do run-worker no ECS do Floci: o
# IP do container auxiliar da rede da tarefa, na playground-floci, que o host
# Linux alcança.
task_health_url() {
  local cluster task_arn task_id address
  cluster="$(floci_aws ssm get-parameter --name "/playground/local/${region}/platform/ecs-cluster/name" --query Parameter.Value)"
  task_arn="$(floci_aws ecs list-tasks --cluster "${cluster}" --service-name run-worker --query 'taskArns[0]')"
  task_id="${task_arn##*/}"
  if [[ ! "${task_id}" =~ ^[0-9a-f]{32}$ ]]; then
    echo "Nenhuma tarefa do run-worker no ECS do Floci: aplique o infra-local-services ou informe HEALTH_URL." >&2
    return 1
  fi
  address="$(docker inspect "floci-aws-playground-netns-${task_id}" \
    -f '{{(index .NetworkSettings.Networks "playground-floci").IPAddress}}')"
  if [[ ! "${address}" =~ ^[0-9]+(\.[0-9]+){3}$ ]]; then
    echo "A tarefa ${task_id} do run-worker não tem endereço na rede playground-floci." >&2
    return 1
  fi
  printf 'http://%s:8080/health\n' "${address}"
}

health_url="${HEALTH_URL:-}"
if [[ -z "${health_url}" ]]; then
  health_url="$(task_health_url)"
fi
readonly health_url

TEMPORAL_ADDRESS="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")"
export TEMPORAL_ADDRESS

temporal_cli() {
  TEMPORAL_NAMESPACE="${namespace}" bash "${repo_root}/infra/local/scripts/temporal-cli.sh" "$@"
}

health="$(curl -s --max-time 5 "${health_url}" || true)"
if [[ "$(jq -r '.status' <<<"${health}" 2>/dev/null)" == "UP" ]]; then
  ok "health UP (${health_url})"
else
  fail "health: esperado UP, veio ${health:-sem resposta}"
fi

result="$(temporal_cli workflow execute --type VerificationWorkflow \
  --task-queue "${task_queue}" --workflow-id "run-worker-${token}" \
  --execution-timeout 30s --input "\"${token}\"" --output json 2>&1 || true)"
if [[ "$(jq -r '.result' <<<"${result}" 2>/dev/null)" == "run-worker:${token}" ]]; then
  ok "workflow de verificação run-worker-${token} concluído pelo worker"
else
  fail "workflow de verificação: ${result}"
fi

exit "${failed}"

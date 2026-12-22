#!/usr/bin/env bash
# Smoke test do run-worker no ar (a task do ECS do Floci, com HEALTH_URL): o
# health e um workflow de verificação executado do começo ao fim no Temporal
# local, pela CLI do infra/local/scripts/temporal-cli.sh.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly region="${AWS_REGION:-us-east-1}"
readonly endpoint="${AWS_ENDPOINT_URL:-http://localhost:4566}"
readonly namespace="${TEMPORAL_NAMESPACE:-process-platform-local}"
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

# NOTE: sem HEALTH_URL, o health é lido de dentro da tarefa do run-worker no ECS
# do Floci, pelo loopback do container, como o health check do ECS faz; o host
# não precisa alcançar as redes do Docker.
task_container() {
  local cluster task_arn task_id
  cluster="$(floci_aws ssm get-parameter --name "/process-platform/local/${region}/platform/ecs-cluster/name" --query Parameter.Value)"
  task_arn="$(floci_aws ecs list-tasks --cluster "${cluster}" --service-name run-worker --query 'taskArns[0]')"
  task_id="${task_arn##*/}"
  if [[ ! "${task_id}" =~ ^[0-9a-f]{32}$ ]]; then
    echo "Nenhuma tarefa do run-worker no ECS do Floci: aplique o infra-local-services ou informe HEALTH_URL." >&2
    return 1
  fi
  printf 'floci-aws-process-platform-ecs-%s-run-worker\n' "${task_id}"
}

health_target="${HEALTH_URL:-}"
if [[ -z "${health_target}" ]]; then
  health_target="$(task_container)"
fi
readonly health_target

read_health() {
  if [[ -n "${HEALTH_URL:-}" ]]; then
    curl -s --max-time 5 "${HEALTH_URL}" || true
    return
  fi
  docker exec "${health_target}" curl -s --max-time 5 http://127.0.0.1:8080/health || true
}

TEMPORAL_ADDRESS="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")"
export TEMPORAL_ADDRESS

temporal_cli() {
  TEMPORAL_NAMESPACE="${namespace}" bash "${repo_root}/infra/local/scripts/temporal-cli.sh" "$@"
}

health="$(read_health)"
if [[ "$(jq -r '.status' <<<"${health}" 2>/dev/null)" == "UP" ]]; then
  ok "health UP (${health_target})"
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

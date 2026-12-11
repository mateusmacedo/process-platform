#!/usr/bin/env bash
# Smoke test do run-worker no ar (`pnpm nx docker:run run-worker`, ou a task do
# ECS com HEALTH_URL): o health e um workflow de verificação executado do
# começo ao fim no Temporal local, pela CLI do container do servidor.
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly health_url="${HEALTH_URL:-http://127.0.0.1:${HOST_PORT:-8080}/health}"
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

temporal_cli() {
  docker compose -f "${repo_root}/infra/local/docker-compose.yml" exec -T \
    temporal temporal --address 127.0.0.1:7233 -n "${namespace}" "$@"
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

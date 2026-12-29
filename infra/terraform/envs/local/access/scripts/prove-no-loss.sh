#!/usr/bin/env bash
# Prova que o access não perde pedido quando entra uma versão nova e quando uma de
# duas instâncias sai (ADR 0066): manda pedidos sem parar durante cada situação e
# conta os que não receberam a resposta do serviço (401, a recusa de quem não tem
# token). A versão nova é provada com o mínimo no ar; para a saída, o script sobe
# para duas instâncias e, no fim, volta ao mínimo.
# Uso: pnpm nx run infra-local-access:prove
# PROVE_CLIENTS (4) é a quantidade de clientes ao mesmo tempo.
set -euo pipefail

# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

readonly clients="${PROVE_CLIENTS:-4}"
readonly settle_seconds=15
readonly recovery_seconds=240
readonly service="access"
readonly instances_to_lose_one=2

api_url="$(ssm_value access/api/base-url)"
cluster="$(ssm_value platform/ecs-cluster/arn)"
target_group="$(output_of target_group_arn)"
min_instances="$(output_of min_instances)"
work_dir="$(mktemp -d)"
readonly api_url cluster target_group min_instances work_dir
client_pids=()

stop_clients() {
  touch "${work_dir}/stop"
  ((${#client_pids[@]} == 0)) || wait "${client_pids[@]}" || true
  client_pids=()
}

set_instances() {
  local count="$1"
  aws_local ecs update-service --cluster "${cluster}" --service "${service}" --desired-count "${count}" >/dev/null
}

leave_as_found() {
  stop_clients
  set_instances "${min_instances}"
}
trap leave_as_found EXIT

send_until_stopped() {
  local log="$1"
  while [[ ! -e "${work_dir}/stop" ]]; do
    printf '%s %s\n' "$(date +%H:%M:%S)" "$(status_of "${api_url}/me")" >>"${log}"
  done
}

start_clients() {
  local situation="$1" client
  trash "${work_dir}/stop" 2>/dev/null || true
  for ((client = 1; client <= clients; client++)); do
    send_until_stopped "${work_dir}/${situation}.${client}" &
    client_pids+=("$!")
  done
}

report() {
  local situation="$1" label="$2" total lost
  total="$(cat "${work_dir}/${situation}".* | wc -l)"
  lost="$(cat "${work_dir}/${situation}".* | awk '$2 != 401' | wc -l)"
  echo "${label}: ${total} pedidos, ${lost} perdidos"
  ((lost == 0)) || {
    cat "${work_dir}/${situation}".* | awk '$2 != 401 { count[$2]++ } END { for (status in count) print "  resposta " status ": " count[status] }'
    return 1
  }
}

running_tasks() {
  aws_local ecs list-tasks --cluster "${cluster}" --service-name "${service}" --desired-status RUNNING | jq -r '.taskArns[]'
}

# NOTE: a volta só conta com as tarefas de antes fora do ar; sem isso, a
# espera terminaria antes de a troca começar.
wait_for_new_instances() {
  local previous="$1" count="$2" waited=0 current
  while ((waited < recovery_seconds)); do
    current="$(running_tasks)"
    if ! grep -qFf <(printf '%s\n' "${previous}") <<<"${current}" &&
      (($(healthy_instances "${target_group}") >= count)); then
      echo "recuperado em ${waited} s"
      return 0
    fi
    sleep 3
    waited=$((waited + 3))
  done
  fail "o serviço não voltou a ${count} instâncias, sem as de antes, em ${recovery_seconds} s"
}

(($(healthy_instances "${target_group}") >= min_instances)) || fail "o access precisa de ${min_instances} instâncias saudáveis antes da prova"

outcome=0

previous="$(running_tasks)"
start_clients release
sleep 3
aws_local ecs update-service --cluster "${cluster}" --service "${service}" --force-new-deployment >/dev/null
wait_for_new_instances "${previous}" "${min_instances}"
sleep "${settle_seconds}"
stop_clients
report release "versão nova" || outcome=1

set_instances "${instances_to_lose_one}"
wait_for_healthy "${target_group}" "${instances_to_lose_one}" || fail "o access não chegou a ${instances_to_lose_one} instâncias saudáveis"
stopped="$(running_tasks | head -1)"
start_clients instance
sleep 3
aws_local ecs stop-task --cluster "${cluster}" --task "${stopped}" --reason "prova sem perda" >/dev/null
wait_for_new_instances "${stopped}" "${instances_to_lose_one}"
sleep "${settle_seconds}"
stop_clients
report instance "parada de uma de duas instâncias" || outcome=1

exit "${outcome}"

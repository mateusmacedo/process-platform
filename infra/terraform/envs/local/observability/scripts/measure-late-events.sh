#!/usr/bin/env bash
# Mede a perda conhecida da leitura do CloudWatch: o receiver consulta janelas
# que não se sobrepõem, e o evento gravado depois da consulta com horário de
# dentro da janela já lida não é buscado de novo. Grava N eventos em dia e N
# atrasados num grupo de teste e conta quantos de cada chegaram ao Loki.
# Uso: measure-late-events.sh [N] [atraso em segundos]
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
readonly total="${1:-20}"
readonly late_seconds="${2:-20}"
readonly poll_seconds=10

# shellcheck source=lib.sh
source "${env_dir}/scripts/lib.sh"

[[ "${total}" =~ ^[0-9]+$ && "${late_seconds}" =~ ^[0-9]+$ ]] || fail "informe números inteiros"

run_id="perda-$(od -An -N6 -tx1 /dev/urandom | tr -d ' \n')"
readonly run_id
log_group="/aws/lambda/perda-observabilidade-local-${run_id#perda-}"
readonly log_group
delete_log_group() {
  aws_floci logs delete-log-group --log-group-name "${log_group}" >/dev/null 2>&1 || true
}
trap delete_log_group EXIT

lines() {
  local kind="$1" count="$2" index
  for ((index = 1; index <= count; index++)); do
    printf '{"level":"INFO","message":"%s %s %s"}\n' "${run_id}" "${kind}" "${index}"
  done
}

arrived() {
  local kind="$1"
  loki_lines "{service_name=\"perda-observabilidade\"} |= \`${run_id} ${kind} \`" | grep -c . || true
}

wait_for_arrivals() {
  local kind="$1" count="$2" started="${SECONDS}"
  until (($(arrived "${kind}") >= count)); do
    ((SECONDS - started <= deadline_seconds)) || fail "os eventos '${kind}' não chegaram em ${deadline_seconds} s"
    sleep 3
  done
}

wait_for_grafana
create_log_group "${log_group}" medida
lines aquecimento 1 | put_log_lines "${log_group}" medida "$(date +%s%3N)"
wait_for_arrivals aquecimento 1

# WHY: só um ciclo sem evento novo leva a janela até o presente.
sleep $((late_seconds + poll_seconds))

lines atrasado "${total}" | put_log_lines "${log_group}" medida "$((($(date +%s) - late_seconds) * 1000))"
lines em-dia "${total}" | put_log_lines "${log_group}" medida "$(date +%s%3N)"
wait_for_arrivals em-dia "${total}"
sleep $((poll_seconds * 2))

echo "em dia:    $(arrived em-dia) de ${total}"
echo "atrasados: $(arrived atrasado) de ${total} (horário ${late_seconds} s antes da gravação)"

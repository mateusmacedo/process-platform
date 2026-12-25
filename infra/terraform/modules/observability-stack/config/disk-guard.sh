# Vigia o disco da máquina para a tarefa do Collector: fica saudável enquanto há
# espaço e sai quando o uso chega ao limite, o que para a tarefa inteira.
#
# NOTE: a conta é a do `disk_full_threshold` do Loki: o usado sobre o total, sem
# descontar a reserva do root. A raiz do container fica no disco da máquina.
# shellcheck shell=sh

used_percent() {
  df -P / | awk 'NR == 2 { print int($3 * 100 / $2) }'
}

say() {
  printf '{"level":"%s","message":"%s","usedPercent":%s,"limitPercent":%s}\n' "$1" "$2" "$3" "${DISK_LIMIT_PERCENT}"
}

used="$(used_percent)"
while [ "${used}" -ge "${DISK_LIMIT_PERCENT}" ]; do
  say warn disk_guard_waiting_for_space "${used}"
  sleep "${DISK_CHECK_SECONDS}"
  used="$(used_percent)"
done
touch "${DISK_READY_FILE}"
say info disk_guard_started "${used}"

while [ "${used}" -lt "${DISK_LIMIT_PERCENT}" ]; do
  sleep "${DISK_CHECK_SECONDS}"
  used="$(used_percent)"
done
say error disk_guard_stopped_the_collector "${used}"
exit 1

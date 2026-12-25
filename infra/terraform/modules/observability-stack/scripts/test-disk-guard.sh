#!/usr/bin/env bash
# Roda a guarda de disco na imagem em que ela vai na tarefa, num container
# descartável e sem rede, com um `df` de mentira, e confere que ela espera sem
# espaço, fica pronta com espaço e sai com falha no limite. Uso:
# test-disk-guard.sh <imagem do grafana>
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly image="${1:?uso: test-disk-guard.sh <imagem do grafana>}"
readonly container="observability-disk-guard-test-$$"
readonly ready_file=/tmp/disk-has-room
readonly deadline_seconds=60

# WHY: função, e não um `df` no PATH, porque o busybox pode preferir o dele.
# shellcheck disable=SC2016
readonly fake_df='df() {
  echo "Filesystem 1024-blocks Used Available Capacity Mounted"
  echo "overlay 100 $(cat /fake-disk/used) 0 0% /"
}'

work_dir="$(mktemp -d)"
touch "${work_dir}/guard.log"
cleanup() {
  docker stop --time 5 "${container}" >/dev/null 2>&1 || true
  trash "${work_dir}" 2>/dev/null || true
}
trap cleanup EXIT

fail() {
  local message="$1"
  echo "erro: ${message}" >&2
  tail -n 30 "${work_dir}/guard.log" >&2
  exit 1
}

# WHY: a troca por renomeação impede a guarda de ler o arquivo pela metade.
use_disk_at() {
  local percent="$1"
  printf '%s\n' "${percent}" >"${work_dir}/used.next"
  chmod 644 "${work_dir}/used.next"
  mv "${work_dir}/used.next" "${work_dir}/used"
}

guard_wrote() {
  local expected="$1"
  grep -q "${expected}" "${work_dir}/guard.log"
}

wait_for_line() {
  local line="$1"
  local started="${SECONDS}"
  while ((SECONDS - started <= deadline_seconds)) && kill -0 "${guard_pid}" 2>/dev/null; do
    if guard_wrote "${line}"; then
      return
    fi
    sleep 1
  done
  guard_wrote "${line}" || fail "a guarda não escreveu ${line}"
}

is_ready() {
  docker exec "${container}" test -f "${ready_file}"
}

real_usage="$(docker run --rm --network none --entrypoint /bin/sh "${image}" -c "df -P / | awk 'NR == 2 { print int(\$3 * 100 / \$2) }'")"
[[ "${real_usage}" =~ ^[0-9]+$ ]] || fail "a imagem não mede o disco com df e awk: '${real_usage}'"

chmod 755 "${work_dir}"
use_disk_at 95

docker run --rm --name "${container}" --network none \
  -e DISK_LIMIT_PERCENT=93 \
  -e DISK_CHECK_SECONDS=1 \
  -e DISK_READY_FILE="${ready_file}" \
  -v "${work_dir}:/fake-disk:ro" \
  --entrypoint /bin/sh \
  "${image}" -c "${fake_df}
$(cat "${module_dir}/config/disk-guard.sh")" >"${work_dir}/guard.log" 2>&1 &
guard_pid=$!

wait_for_line disk_guard_waiting_for_space
if is_ready; then
  fail "a guarda ficou pronta com o disco acima do limite"
fi

use_disk_at 92
wait_for_line disk_guard_started
is_ready || fail "a guarda não ficou pronta com espaço no disco"

use_disk_at 93
wait_for_line disk_guard_stopped_the_collector
guard_status=0
wait "${guard_pid}" || guard_status=$?
((guard_status == 1)) || fail "a guarda saiu com ${guard_status}, e não com 1"

echo "ok     guarda de disco: espera sem espaço, fica pronta e sai no limite"

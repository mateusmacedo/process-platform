#!/bin/sh
# Parte o servidor do Temporal no container `temporal` (imagem
# temporalio/server): grava o dynamic config, que a imagem exige e não traz, e
# chama o entrypoint da imagem. Com TEMPORAL_START_RETRY=true, tenta de novo até
# o schema existir (o servidor sai em segundos sem ele), em vez de deixar a
# tarefa cair, e repassa o SIGTERM ao servidor.
set -eu

: "${DYNAMIC_CONFIG_FILE_PATH:?defina DYNAMIC_CONFIG_FILE_PATH}"
: "${TEMPORAL_DYNAMIC_CONFIG:?defina TEMPORAL_DYNAMIC_CONFIG}"
readonly retry_delay=3

printf '%s' "${TEMPORAL_DYNAMIC_CONFIG}" >"${DYNAMIC_CONFIG_FILE_PATH}"

if [ "${TEMPORAL_START_RETRY:-false}" != "true" ]; then
  exec /etc/temporal/entrypoint.sh
fi

server_pid=0

stop_server() {
  if [ "${server_pid}" -ne 0 ]; then
    kill -TERM "${server_pid}" 2>/dev/null || true
    wait "${server_pid}" || true
  fi
  exit 0
}

trap stop_server TERM INT

attempt=1
while :; do
  /etc/temporal/entrypoint.sh &
  server_pid=$!
  if wait "${server_pid}"; then
    exit 0
  fi
  server_pid=0
  echo "temporal: o servidor saiu na tentativa ${attempt}; nova partida em ${retry_delay} s (o schema pode estar a caminho)" >&2
  attempt=$((attempt + 1))
  sleep "${retry_delay}"
done

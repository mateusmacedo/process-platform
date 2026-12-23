#!/usr/bin/env bash
# Confere a pilha aplicada: envia o trace de teste ao Collector de dentro da rede
# do Floci, lê o trace no Tempo e pelo Grafana e falha se alguma marca falsa
# aparecer. Confere também a recusa ao acesso anônimo.
# A consulta autenticada roda dentro do container do Grafana, com a senha que o
# ECS injetou nele: o valor não sai de lá nem passa por este script.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
readonly module_dir="${env_dir}/../../../modules/observability-stack"
readonly grafana_url="${GRAFANA_URL:-https://localhost:8443/grafana}"
readonly domain="${SERVICE_DISCOVERY_DOMAIN:-local.process-platform.internal}"
readonly deadline_seconds="${SMOKE_TIMEOUT_SECONDS:-120}"
readonly floci_alb_url="https://floci/grafana"

fail() {
  echo "erro: $*" >&2
  exit 1
}

[[ "${grafana_url}" =~ ^https://(localhost|127\.0\.0\.1)(:[0-9]+)?/ ]] ||
  fail "o smoke só fala com o Grafana do Floci em loopback, e não ${grafana_url}"

grafana_container="$(docker ps --format '{{.Names}}' | grep -E '^floci-aws-process-platform-ecs-.*-grafana$' | head -n 1 || true)"
readonly grafana_container
[[ -n "${grafana_container}" ]] || fail "o container do Grafana não está no ar; aplique o infra-local-observability"

# WHY: o nome do Cloud Map só resolve em container criado pelo Floci, que usa o
# DNS dele; por isso o cliente é o próprio container do Grafana.
in_floci_network() {
  docker exec -i "${grafana_container}" curl --silent --show-error --max-time 10 "$@"
}

# WHY: a senha vai pelo arquivo de configuração do curl na entrada padrão, para
# não aparecer na lista de processos; o certificado do listener é o autoassinado
# de localhost.
grafana_get() {
  docker exec "${grafana_container}" sh -c '
    printf "user = \"admin:%s\"\n" "${GF_SECURITY_ADMIN_PASSWORD}" |
      curl --insecure --silent --show-error --fail --max-time 30 --config - "$1"
  ' sh "$1"
}

anonymous_status() {
  curl --insecure --silent --output /dev/null --max-time 10 -w '%{http_code}' "$1" || true
}

# NOTE: o Grafana leva cerca de um minuto para partir; até lá o ALB devolve 502.
wait_for_grafana() {
  local started="${SECONDS}"
  until [[ "$(anonymous_status "${grafana_url}/api/health")" == "200" ]]; do
    ((SECONDS - started <= deadline_seconds)) || fail "o Grafana não ficou saudável em ${deadline_seconds} s"
    sleep 3
  done
}

wait_for_grafana
echo "ok     Grafana saudável pelo ALB"

trace_id="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
readonly trace_id

status="$(bash "${module_dir}/scripts/render-fixture.sh" "${trace_id}" |
  in_floci_network -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' \
    --data-binary @- "http://otel-collector.${domain}:4318/v1/traces")"
[[ "${status}" == "200" ]] || fail "o Collector devolveu ${status} ao receber o trace"
echo "ok     trace ${trace_id} aceito pelo Collector"

assert_trace() {
  local origin="$1" body="$2" expected
  for expected in 'smoke-observabilidade' '/v1/workspaces/{workspaceId}/boards' 'java.lang.IllegalStateException'; do
    grep -qF -- "${expected}" <<<"${body}" || fail "${origin}: '${expected}' não está no trace"
  done
  if grep -oE 'MARCA-[A-Z-]+' <<<"${body}" | sort -u >&2; then
    fail "${origin}: marca falsa gravada"
  fi
}

# WHY: o trace completo é o que tem o último span enviado.
started="${SECONDS}"
until tempo_trace="$(in_floci_network "http://tempo.${domain}:3200/api/traces/${trace_id}")" &&
  grep -qF 'ler {id}' <<<"${tempo_trace}"; do
  ((SECONDS - started <= deadline_seconds)) || fail "o trace não chegou ao Tempo em ${deadline_seconds} s"
  sleep 3
done
assert_trace Tempo "${tempo_trace}"
echo "ok     trace no Tempo, sem marca falsa"

grafana_trace="$(grafana_get "${floci_alb_url}/api/datasources/proxy/uid/tempo/api/traces/${trace_id}")"
assert_trace Grafana "${grafana_trace}"
echo "ok     o mesmo trace pelo Grafana"

anonymous="$(anonymous_status "${grafana_url}/api/datasources")"
readonly anonymous
[[ "${anonymous}" == "401" ]] || fail "o Grafana devolveu ${anonymous} ao anônimo, e não 401"
echo "ok     anônimo recusado com 401"

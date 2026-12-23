#!/usr/bin/env bash
# Confere a pilha aplicada: envia o trace de teste ao Collector, de dentro da
# rede do Floci e pelo endereço publicado no SSM, lê o trace no Tempo e a rota no
# Prometheus pelo Grafana, grava uma linha de log de teste no CloudWatch do Floci
# e a busca no Loki pelo requestId, e falha se alguma marca falsa aparecer.
# Confere também a recusa ao acesso anônimo.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
readonly module_dir="${env_dir}/../../../modules/observability-stack"

# shellcheck source=lib.sh
source "${env_dir}/scripts/lib.sh"

wait_for_grafana
echo "ok     Grafana saudável pelo ALB"

trace_id="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
readonly trace_id

otlp_endpoint="$(ssm_value observability/otlp/endpoint)"
readonly otlp_endpoint

status="$(bash "${module_dir}/scripts/render-fixture.sh" "${trace_id}" |
  in_floci_network -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' \
    --data-binary @- "${otlp_endpoint}/v1/traces")"
[[ "${status}" == "200" ]] || fail "o Collector devolveu ${status} ao receber o trace"
echo "ok     trace ${trace_id} aceito pelo Collector"

# WHY: o trace completo é o que tem o último span enviado; antes dele o Tempo
# responde 404.
read_trace() {
  grafana_get "${floci_alb_url}/api/datasources/proxy/uid/tempo/api/traces/${trace_id}" 2>/dev/null
}

started="${SECONDS}"
until trace="$(read_trace)" && grep -qF 'ler {id}' <<<"${trace}"; do
  ((SECONDS - started <= deadline_seconds)) || fail "o trace não chegou ao Tempo em ${deadline_seconds} s"
  sleep 3
done
for expected in 'smoke-observabilidade' '/v1/workspaces/{workspaceId}/boards' 'java.lang.IllegalStateException'; do
  grep -qF -- "${expected}" <<<"${trace}" || fail "'${expected}' não está no trace"
done
if grep -oE 'MARCA-[A-Z-]+' <<<"${trace}" | sort -u >&2; then
  fail "marca falsa gravada no Tempo"
fi
echo "ok     trace no Tempo, lido pelo Grafana, sem marca falsa"

# NOTE: o Collector envia as medidas a cada 15 s.
readonly selector='{__name__="traces_span_metrics_calls_total",service_name="smoke-observabilidade"}'
read_series() {
  prometheus_get "series?match[]=$(jq -rn --arg q "${selector}" '$q | @uri')" 2>/dev/null
}
started="${SECONDS}"
until series="$(read_series)" && jq -e 'any(.data[];
  .http_route == "/v1/workspaces/{workspaceId}/boards" and .http_response_status_class == "5xx")' <<<"${series}" >/dev/null; do
  ((SECONDS - started <= deadline_seconds)) || fail "a rota com erro não chegou ao Prometheus em ${deadline_seconds} s"
  sleep 3
done
extra="$(jq -r '.data[] | keys[]' <<<"${series}" | sort -u |
  grep -vxE '__name__|job|service_name|http_request_method|http_route|http_response_status_class|otel_scope_name|otel_scope_schema_url|otel_scope_version' || true)"
[[ -z "${extra}" ]] || fail "rótulo fora da lista nas medidas: ${extra}"
if grep -oE 'MARCA-[A-Z-]+|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' <<<"${series}" | sort -u >&2; then
  fail "id ou marca falsa numa série"
fi
echo "ok     rota com 5xx no Prometheus, sem id"

anonymous="$(anonymous_status "${grafana_url}/api/datasources")"
readonly anonymous
[[ "${anonymous}" == "401" ]] || fail "o Grafana devolveu ${anonymous} ao anônimo, e não 401"
echo "ok     anônimo recusado com 401"

request_id="smoke-${trace_id}"
readonly request_id
log_group="/aws/lambda/smoke-observabilidade-local-${trace_id:0:12}"
readonly log_group
delete_log_group() {
  aws_floci logs delete-log-group --log-group-name "${log_group}" >/dev/null 2>&1 || true
}
trap delete_log_group EXIT

create_log_group "${log_group}" smoke
jq -nc --arg request "${request_id}" --arg trace "${trace_id}" \
  '{level: "ERROR", requestId: $request, traceId: $trace, token: "MARCA-TOKEN",
    message: "Authorization: Bearer MARCA-BEARER jwt eyJhbGciOiJub25lIn0.eyJMARCA-JWT"}' |
  put_log_lines "${log_group}" smoke "$(date +%s%3N)"
echo "ok     linha de log gravada em ${log_group}"

started="${SECONDS}"
until log_lines="$(loki_lines "{service_name=~\".+\"} |= \`${request_id}\`")" && [[ -n "${log_lines}" ]]; do
  ((SECONDS - started <= deadline_seconds)) || fail "a linha não chegou ao Loki em ${deadline_seconds} s"
  sleep 3
done
echo "ok     linha achada pelo requestId em $((SECONDS - started)) s"
grep -qF -- "${trace_id}" <<<"${log_lines}" || fail "a linha chegou sem o traceId"
if grep -oE 'MARCA-[A-Z-]+' <<<"${log_lines}" | sort -u >&2; then
  fail "Loki: marca falsa gravada"
fi
echo "ok     linha sem marca falsa"

errors="$(loki_lines "{service_name=\"smoke-observabilidade\", level=\"ERROR\"} |= \`${request_id}\`")"
[[ -n "${errors}" ]] || fail "a linha não saiu pelos rótulos de serviço e nível"
labels="$(loki_get labels | jq -r '.data[]' | grep -vxE 'service_name|level' || true)"
[[ -z "${labels}" ]] || fail "rótulo além de serviço e nível: ${labels}"
echo "ok     só serviço e nível são rótulos"

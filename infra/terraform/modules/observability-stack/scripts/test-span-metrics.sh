#!/usr/bin/env bash
# Passa um trace com ids e marcas falsas pelo Collector da pilha até um
# Prometheus, os dois em containers descartáveis e sem rede, e confere as séries:
# os nomes que os painéis usam, os rótulos permitidos, a contagem e nenhum id.
# Junto, passa as medidas de duas instâncias de um serviço e confere que só as da
# JVM chegam, com o id da instância como único rótulo novo.
# Uso: test-span-metrics.sh <imagem do collector> <imagem do prometheus>
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly collector_image="${1:?uso: test-span-metrics.sh <collector> <prometheus>}"
readonly prometheus_image="${2:?uso: test-span-metrics.sh <collector> <prometheus>}"
readonly prometheus="observability-metrics-test-prometheus-$$"
readonly collector="observability-metrics-test-collector-$$"
readonly deadline_seconds=90
readonly prometheus_url="http://127.0.0.1:9090"

work_dir="$(mktemp -d)"
cleanup() {
  docker stop --time 5 "${collector}" "${prometheus}" >/dev/null 2>&1 || true
  trash "${work_dir}" 2>/dev/null || true
}
trap cleanup EXIT

# NOTE: o terraform console de uma pasta vazia só renderiza o modelo; a saída vem
# entre as linhas do heredoc.
printf 'templatefile("%s", { scrape_targets = {} })\n' "${module_dir}/config/prometheus.yaml.tftpl" |
  terraform -chdir="${work_dir}" console | sed '1{/^<<EOT$/d}; ${/^EOT$/d}' >"${work_dir}/prometheus.yaml"

now="$(date +%s)"
trace_id="$(od -An -N16 -tx1 /dev/urandom | tr -d ' \n')"
readonly trace_id
sed -e "s/__TRACE_ID__/${trace_id}/g" \
  -e "s/__START_NANOS__/${now}000000000/g" -e "s/__END_NANOS__/${now}020000000/g" -e "s/__SLOW_END_NANOS__/$((now + 3))000000000/g" \
  "${module_dir}/tests/fixtures/metrics-trace.json" | jq -c . >"${work_dir}/trace.json"
sed -e "s/__START_NANOS__/$((now - 15))000000000/g" -e "s/__END_NANOS__/${now}000000000/g" \
  "${module_dir}/tests/fixtures/instance-metrics.json" | jq -c . >"${work_dir}/instance-metrics.json"
bash "${module_dir}/scripts/render-collector-config.sh" >"${work_dir}/collector.yaml"
chmod 755 "${work_dir}"
chmod 644 "${work_dir}/trace.json" "${work_dir}/instance-metrics.json" "${work_dir}/prometheus.yaml" "${work_dir}/collector.yaml"

docker run --rm --detach --name "${prometheus}" --network none \
  -v "${work_dir}/prometheus.yaml:/etc/prometheus/prometheus.yml:ro" \
  "${prometheus_image}" --config.file=/etc/prometheus/prometheus.yml \
  --web.enable-otlp-receiver \
  --enable-feature=exemplar-storage,created-timestamp-zero-ingestion >/dev/null

docker run --rm --name "${collector}" --network "container:${prometheus}" \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e LOKI_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e PROMETHEUS_OTLP_ENDPOINT="${prometheus_url}/api/v1/otlp" \
  -v "${work_dir}/collector.yaml:/etc/collector.yaml:ro" \
  -v "${module_dir}/tests/fixtures/collector-metrics-test-overlay.yaml:/etc/overlay.yaml:ro" \
  -v "${work_dir}:/fixtures:ro" \
  "${collector_image}" --config=/etc/collector.yaml --config=/etc/overlay.yaml >"${work_dir}/collector.log" 2>&1 &

prometheus_get() {
  local path="$1"
  docker exec "${prometheus}" wget -qO- "${prometheus_url}/api/v1/${path}"
}

query() {
  local expression="$1"
  prometheus_get "query?query=$(jq -rn --arg q "${expression}" '$q | @uri')" |
    jq -r '.data.result[0].value[1] // "0"'
}

started="${SECONDS}"
until [[ "$(query 'sum(traces_span_metrics_calls_total)' 2>/dev/null)" == "5" &&
  "$(query 'count(otelcol_receiver_accepted_spans_total)' 2>/dev/null)" != "0" &&
  "$(query 'count(jvm_memory_used_bytes)' 2>/dev/null)" == "2" ]]; do
  if ((SECONDS - started > deadline_seconds)); then
    echo "erro: as medidas não chegaram em ${deadline_seconds} s" >&2
    query 'sum(traces_span_metrics_calls_total)' >&2 || true
    prometheus_get 'label/__name__/values' >&2 || true
    tail -n 30 "${work_dir}/collector.log" >&2
    exit 1
  fi
  sleep 3
done

failures=0
check() {
  local expected="$1" expression="$2" actual
  actual="$(query "${expression}")"
  [[ "${actual}" == "${expected}" ]] || {
    echo "erro: ${expression} devolveu ${actual}, e não ${expected}" >&2
    failures=1
  }
}

readonly route='http_route="/v1/workspaces/{workspaceId}/boards"'
# NOTE: a série nasce em zero, e a contagem do período é exata mesmo para um
# único pedido; é a conta que as tabelas dos painéis fazem.
readonly errors="traces_span_metrics_calls_total{${route},http_response_status_class=\"5xx\"}[10m]"
check 1 "sum(max_over_time(${errors}) - min_over_time(${errors}))"
# NOTE: o histograma também nasce em zero, para o `rate()` dos gráficos.
check 0 'min(min_over_time(traces_span_metrics_duration_seconds_count[10m]))'
check 2 "sum(traces_span_metrics_calls_total{service_name=\"board\",${route},http_response_status_class=\"2xx\"})"
check 1 "sum(traces_span_metrics_calls_total{${route},http_response_status_class=\"5xx\"})"
check 1 'sum(traces_span_metrics_calls_total{http_route="/v1/boards/{id}/cards/{id}",http_request_method="_OTHER",http_response_status_class="4xx"})'
check 5 'sum(traces_span_metrics_duration_seconds_count)'
check 1 'count(count by (instance, job) (otelcol_receiver_accepted_spans_total{job="otel-collector",instance="otel-collector"}))'

check 2 'count(count by (instance) (jvm_cpu_recent_utilization_ratio{service_name="access"}))'
check 1000 'jvm_memory_used_bytes{service_name="access",instance="instancia-a",jvm_memory_type="heap"}'
check 0 'count({__name__=~"http_server_.+"})'

instance_series="$(prometheus_get "series?match[]=$(jq -rn '"{__name__=~\"jvm_.+\"}" | @uri')")"
instance_labels='__name__|instance|job|service_name|jvm_memory_type|jvm_memory_pool_name|otel_scope_name|otel_scope_schema_url|otel_scope_version'
extra="$(jq -r '.data[] | keys[]' <<<"${instance_series}" | sort -u | grep -vxE "${instance_labels}" || true)"
[[ -z "${extra}" ]] || {
  echo "erro: rótulo fora da lista nas medidas de instância: ${extra}" >&2
  failures=1
}
if grep -oE 'MARCA-[A-Z0-9-]+' <<<"${instance_series}" | sort -u >&2; then
  echo "erro: marca falsa numa medida de instância" >&2
  failures=1
fi

series="$(prometheus_get "series?match[]=$(jq -rn '"{__name__=~\"traces_.+|target_info\"}" | @uri')")"
allowed='__name__|le|job|service_name|http_request_method|http_route|http_response_status_class|otel_scope_name|otel_scope_schema_url|otel_scope_version'
extra="$(jq -r '.data[] | select(.__name__ != "target_info") | keys[]' <<<"${series}" | sort -u | grep -vxE "${allowed}" || true)"
[[ -z "${extra}" ]] || {
  echo "erro: rótulo fora da lista: ${extra}" >&2
  failures=1
}
if grep -oE 'MARCA-[A-Z0-9-]+|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' <<<"${series}" | sort -u >&2; then
  echo "erro: id ou marca falsa numa série" >&2
  failures=1
fi

# NOTE: o ponto do erro, nos dois gráficos que pedem exemplo, leva ao trace
# enviado.
for series_name in traces_span_metrics_calls_total traces_span_metrics_duration_seconds_bucket; do
  selector="${series_name}{http_response_status_class=\"5xx\"}"
  prometheus_get "query_exemplars?query=$(jq -rn --arg q "${selector}" '$q | @uri')&start=$((now - 600))&end=$((now + 600))" |
    jq -e --arg id "${trace_id}" 'any(.data[].exemplars[]; .labels.trace_id == $id)' >/dev/null || {
    echo "erro: ${series_name} com 5xx não traz o exemplo do trace enviado" >&2
    failures=1
  }
done

while read -r expression; do
  expression="${expression//'$__range'/10m}"
  expression="${expression//'$__rate_interval'/1m}"
  expression="${expression//'$service'/board}"
  prometheus_get "query?query=$(jq -rn --arg q "${expression}" '$q | @uri')" 2>/dev/null |
    jq -e '.status == "success"' >/dev/null || {
    echo "erro: o Prometheus recusou a consulta de um painel: ${expression}" >&2
    failures=1
  }
done < <(jq -r '.panels[].targets[] | select(.datasource.uid == "prometheus") | .expr' \
  "${module_dir}"/config/grafana-dashboard-{services,service,stack,access}.json)

# NOTE: a série de um pedido só tem de entrar no percentil: é a partida a frio de
# uma Lambda.
table_p95() {
  local dashboard="$1" ref="$2" label="$3" value="$4" expression
  expression="$(jq -r --arg ref "${ref}" '.panels[] | select(.id == 1) | .targets[] | select(.refId == $ref) | .expr' \
    "${module_dir}/config/grafana-dashboard-${dashboard}.json")"
  expression="${expression//'$__range'/10m}"
  expression="${expression//'$service'/board}"
  prometheus_get "query?query=$(jq -rn --arg q "${expression}" '$q | @uri')" |
    jq -r --arg label "${label}" --arg value "${value}" '.data.result[] | select(.metric[$label] == $value) | .value[1]'
}

check_p95() {
  local low="$1" high="$2" actual
  shift 2
  actual="$(table_p95 "$@")"
  awk -v value="${actual}" -v low="${low}" -v high="${high}" \
    'BEGIN { exit !(value ~ /^[0-9.]+$/ && value + 0 > low && value + 0 <= high) }' || {
    echo "erro: p95 da tabela $1/$2 para $4 devolveu '${actual}', fora de (${low}, ${high}]" >&2
    failures=1
  }
}

check_p95 2.5 5 services C service_name board
check_p95 2.5 5 service E http_route '/v1/workspaces/{workspaceId}/boards'
check_p95 0.01 0.025 service E http_route '/v1/boards/{id}/cards/{id}'

names="$(prometheus_get 'label/__name__/values' | jq -r '.data[]')"
while read -r metric; do
  # NOTE: estas só existem depois de uma falha de envio ou de uma linha de log.
  [[ "${metric}" =~ (send_failed|log_records) ]] && continue
  grep -qxF -- "${metric}" <<<"${names}" || {
    echo "erro: o painel usa ${metric}, que o Prometheus não tem" >&2
    failures=1
  }
done < <(grep -ohE '(traces_span_metrics|otelcol)_[a-z_]+' "${module_dir}"/config/grafana-dashboard-*.json | sort -u)
[[ "$(query 'sum(otelcol_processor_outgoing_items_total{processor="filter/server_only"})')" == "5" ]] || {
  echo "erro: a entrada do conector não é contada como o painel Pilha espera" >&2
  failures=1
}

((failures == 0)) || exit 1
echo "ok     medidas por rota sem id, com os rótulos permitidos e com exemplo do trace"

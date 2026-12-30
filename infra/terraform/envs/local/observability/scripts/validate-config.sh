#!/usr/bin/env bash
# Valida a configuração do Collector, a do Tempo, a do Loki e a do Prometheus com
# as imagens fixadas, passa o trace e o log de teste pelo Collector e exercita a
# guarda de disco, sempre em containers descartáveis e sem rede. Não precisa do
# Floci.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
module_dir="$(cd "${env_dir}/../../../modules/observability-stack" && pwd)"
readonly module_dir

pinned_image() {
  local variable="$1" value
  value="$(sed -n "s/^${variable} *= *\"\([^\"]*\)\"$/\1/p" "${env_dir}/images.auto.tfvars")"
  [[ "${value}" =~ ^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$ ]] || {
    echo "erro: ${variable} ausente ou fora do formato <imagem>:<tag>@sha256:<digest>" >&2
    exit 1
  }
  printf '%s\n' "${value}"
}

image="$(pinned_image collector_image)"
tempo_image="$(pinned_image tempo_image)"
loki_image="$(pinned_image loki_image)"
prometheus_image="$(pinned_image prometheus_image)"
grafana_image="$(pinned_image grafana_image)"

work_dir="$(mktemp -d)"
trap 'trash "${work_dir}" 2>/dev/null || true' EXIT

# NOTE: o terraform console de uma pasta vazia só renderiza o modelo; a saída vem
# entre as linhas do heredoc.
printf 'templatefile("%s", { region = "us-east-1", sources = { lambda = "/aws/lambda/", run_worker = "/ecs/run-worker" } })\n' \
  "${module_dir}/config/log-sources.yaml.tftpl" |
  terraform -chdir="${work_dir}" console | sed '1{/^<<EOT$/d}; ${/^EOT$/d}' >"${work_dir}/log-sources.yaml"
chmod 755 "${work_dir}"
printf 'templatefile("%s", { scrape_targets = { tempo = "tempo:3200", loki = "loki:3100" } })\n' \
  "${module_dir}/config/prometheus.yaml.tftpl" |
  terraform -chdir="${work_dir}" console | sed '1{/^<<EOT$/d}; ${/^EOT$/d}' >"${work_dir}/prometheus.yaml"
bash "${module_dir}/scripts/render-collector-config.sh" >"${work_dir}/collector.yaml"
chmod 644 "${work_dir}/log-sources.yaml" "${work_dir}/prometheus.yaml" "${work_dir}/collector.yaml"

docker run --rm --network none \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e LOKI_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e PROMETHEUS_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -v "${work_dir}/collector.yaml:/etc/collector.yaml:ro" \
  -v "${work_dir}/log-sources.yaml:/etc/log-sources.yaml:ro" \
  "${image}" validate --config=/etc/collector.yaml --config=/etc/log-sources.yaml
echo "ok     configuração do Collector válida"

docker run --rm --network none \
  -v "${module_dir}/config/tempo.yaml:/etc/tempo.yaml:ro" \
  "${tempo_image}" -config.file=/etc/tempo.yaml -config.expand-env=true -config.verify=true
echo "ok     configuração do Tempo válida"

docker run --rm --network none \
  -v "${module_dir}/config/loki.yaml:/etc/loki.yaml:ro" \
  "${loki_image}" -config.file=/etc/loki.yaml -config.expand-env=true -verify-config
echo "ok     configuração do Loki válida"

docker run --rm --network none --entrypoint /bin/promtool \
  -v "${work_dir}/prometheus.yaml:/etc/prometheus.yaml:ro" \
  "${prometheus_image}" check config /etc/prometheus.yaml
echo "ok     configuração do Prometheus válida"

bash "${module_dir}/scripts/test-disk-guard.sh" "${grafana_image}"
bash "${module_dir}/scripts/test-redaction.sh" "${image}"
bash "${module_dir}/scripts/test-log-redaction.sh" "${image}"
bash "${module_dir}/scripts/test-span-metrics.sh" "${image}" "${prometheus_image}"

#!/usr/bin/env bash
# Valida a configuração do Collector e a do Loki com as imagens fixadas e passa
# o trace e o log de teste pelo Collector, sempre em containers descartáveis e sem
# rede. Não precisa do Floci.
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
loki_image="$(pinned_image loki_image)"

work_dir="$(mktemp -d)"
trap 'trash "${work_dir}" 2>/dev/null || true' EXIT

# NOTE: o terraform console de uma pasta vazia só renderiza o modelo; a saída vem
# entre as linhas do heredoc.
printf 'templatefile("%s", { region = "us-east-1", sources = { lambda = "/aws/lambda/", run_worker = "/ecs/run-worker" } })\n' \
  "${module_dir}/config/log-sources.yaml.tftpl" |
  terraform -chdir="${work_dir}" console | sed '1{/^<<EOT$/d}; ${/^EOT$/d}' >"${work_dir}/log-sources.yaml"
chmod 755 "${work_dir}"
chmod 644 "${work_dir}/log-sources.yaml"

docker run --rm --network none \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -e LOKI_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -v "${module_dir}/config/collector.yaml:/etc/collector.yaml:ro" \
  -v "${work_dir}/log-sources.yaml:/etc/log-sources.yaml:ro" \
  "${image}" validate --config=/etc/collector.yaml --config=/etc/log-sources.yaml
echo "ok     configuração do Collector válida"

docker run --rm --network none \
  -v "${module_dir}/config/loki.yaml:/etc/loki.yaml:ro" \
  "${loki_image}" -config.file=/etc/loki.yaml -verify-config
echo "ok     configuração do Loki válida"

bash "${module_dir}/scripts/test-redaction.sh" "${image}"
bash "${module_dir}/scripts/test-log-redaction.sh" "${image}"

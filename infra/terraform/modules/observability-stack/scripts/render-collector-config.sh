#!/usr/bin/env bash
# Escreve na saída padrão a configuração do Collector com a lista de atributos de
# span no lugar do marcador, como o main.tf faz para a tarefa. Uso:
# render-collector-config.sh
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly marker="__SPAN_ATTRIBUTES__"
readonly attributes_file="${module_dir}/../../../../packages/contracts/telemetry/span-attributes.json"

attributes="$(jq -ce '.attributes' "${attributes_file}")"
config="$(<"${module_dir}/config/collector.yaml")"
[[ "${config}" == *"${marker}"* ]] || {
  echo "erro: config/collector.yaml sem o marcador ${marker}" >&2
  exit 1
}
printf '%s\n' "${config//${marker}/${attributes}}"

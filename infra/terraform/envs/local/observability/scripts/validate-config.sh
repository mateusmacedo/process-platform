#!/usr/bin/env bash
# Valida a configuração do Collector com o próprio Collector da imagem fixada e
# passa o trace de teste por ele, nos dois casos num container descartável e sem
# rede. Não precisa do Floci.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
module_dir="$(cd "${env_dir}/../../../modules/observability-stack" && pwd)"
readonly module_dir

image="$(sed -n 's/^collector_image *= *"\([^"]*\)"$/\1/p' "${env_dir}/images.auto.tfvars")"
[[ "${image}" =~ ^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$ ]] || {
  echo "erro: collector_image ausente ou fora do formato <imagem>:<tag>@sha256:<digest>" >&2
  exit 1
}

docker run --rm --network none \
  -e TEMPO_OTLP_ENDPOINT=http://127.0.0.1:1 \
  -v "${module_dir}/config/collector.yaml:/etc/collector.yaml:ro" \
  "${image}" validate --config=/etc/collector.yaml
echo "ok     configuração do Collector válida"

bash "${module_dir}/scripts/test-redaction.sh" "${image}"

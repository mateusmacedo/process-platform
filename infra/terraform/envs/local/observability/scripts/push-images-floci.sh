#!/usr/bin/env bash
# Espelha no ECR do Floci (L3) as imagens oficiais da pilha de observabilidade
# fixadas em images.auto.tfvars, com a tag de origem e o começo do digest, antes
# do apply deste env.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
repo_root="$(git -C "${env_dir}" rev-parse --show-toplevel)"
readonly repo_root

pinned_image() {
  local variable="$1" value
  value="$(sed -n "s/^${variable} *= *\"\\([^\"]*\\)\"$/\\1/p" "${env_dir}/images.auto.tfvars")"
  [[ -n "${value}" ]] || {
    echo "erro: ${variable} não está em ${env_dir}/images.auto.tfvars" >&2
    exit 1
  }
  printf '%s\n' "${value}"
}

collector_image="$(pinned_image collector_image)"
tempo_image="$(pinned_image tempo_image)"
loki_image="$(pinned_image loki_image)"
prometheus_image="$(pinned_image prometheus_image)"
grafana_image="$(pinned_image grafana_image)"

bash "${repo_root}/tools/container/image.sh" mirror-floci otel-collector "${collector_image}"
bash "${repo_root}/tools/container/image.sh" mirror-floci tempo "${tempo_image}"
bash "${repo_root}/tools/container/image.sh" mirror-floci loki "${loki_image}"
bash "${repo_root}/tools/container/image.sh" mirror-floci prometheus "${prometheus_image}"
bash "${repo_root}/tools/container/image.sh" mirror-floci grafana "${grafana_image}"

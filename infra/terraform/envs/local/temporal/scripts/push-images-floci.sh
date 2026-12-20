#!/usr/bin/env bash
# Espelha no ECR do Floci (L3) as imagens oficiais do Temporal fixadas em
# images.auto.tfvars, com a tag de origem e o começo do digest, antes do apply
# deste env.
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

server_image="$(pinned_image server_image)"
admin_tools_image="$(pinned_image admin_tools_image)"

bash "${repo_root}/tools/container/image.sh" mirror-floci temporal-server "${server_image}"
bash "${repo_root}/tools/container/image.sh" mirror-floci temporal-admin-tools "${admin_tools_image}"

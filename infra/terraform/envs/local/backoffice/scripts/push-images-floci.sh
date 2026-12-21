#!/usr/bin/env bash
# Espelha no ECR do Floci (L3) a imagem do Node fixada em images.auto.tfvars,
# com a tag de origem e o começo do digest, antes do apply deste env.
set -euo pipefail

env_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly env_dir
repo_root="$(git -C "${env_dir}" rev-parse --show-toplevel)"
readonly repo_root

panel_image="$(sed -n 's/^panel_image *= *"\([^"]*\)"$/\1/p' "${env_dir}/images.auto.tfvars")"
if [[ -z "${panel_image}" ]]; then
  echo "erro: panel_image não está em ${env_dir}/images.auto.tfvars" >&2
  exit 1
fi

bash "${repo_root}/tools/container/image.sh" mirror-floci backoffice-dev "${panel_image}"

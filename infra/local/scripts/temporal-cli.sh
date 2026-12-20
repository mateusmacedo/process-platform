#!/usr/bin/env bash
# Roda a CLI do Temporal (a da imagem admin-tools fixada no env temporal do
# Terraform) contra o servidor no ECS do Floci, num container na rede
# playground-floci. O namespace vem de TEMPORAL_NAMESPACE (padrão:
# playground-local), e o endereço, de TEMPORAL_ADDRESS ou, sem ela, do
# temporal-address.sh. Exemplo: temporal-cli.sh workflow list
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
readonly script_dir
readonly images_file="${script_dir}/../../terraform/envs/local/temporal/images.auto.tfvars"

image="$(sed -n 's/^admin_tools_image *= *"\([^"]*\)"$/\1/p' "${images_file}")"
[[ "${image}" =~ ^[a-z0-9./_-]+:[A-Za-z0-9._-]+@sha256:[a-f0-9]{64}$ ]] || {
  echo "temporal-cli: admin_tools_image ausente ou fora do formato <imagem>:<tag>@sha256:<digest> em ${images_file}" >&2
  exit 1
}
address="${TEMPORAL_ADDRESS:-$(bash "${script_dir}/temporal-address.sh")}"

exec docker run --rm -i --network playground-floci \
  -e TEMPORAL_ADDRESS="${address}" \
  -e TEMPORAL_NAMESPACE="${TEMPORAL_NAMESPACE:-playground-local}" \
  --entrypoint temporal "${image}" "$@"

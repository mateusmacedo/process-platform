#!/usr/bin/env bash
# Marca a versão da imagem implantada (IMAGE_TAG ou image-tag.sh) como a
# corrente da deployment run-worker no Temporal do Floci, depois do apply, quando
# o worker novo já busca tarefas: só a corrente recebe workflows novos
# (Worker Versioning, ADR 0029; README do run-worker).
set -euo pipefail

repo_root="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
readonly repo_root
readonly namespace="${TEMPORAL_NAMESPACE:-process-platform-local}"
readonly deployment=run-worker
readonly wait_seconds="${PROMOTE_WAIT_SECONDS:-180}"
build_id="${IMAGE_TAG:-$(bash "${repo_root}/tools/container/image-tag.sh")}"
readonly build_id

TEMPORAL_ADDRESS="$(bash "${repo_root}/infra/local/scripts/temporal-address.sh")"
export TEMPORAL_ADDRESS

temporal_cli() {
  TEMPORAL_NAMESPACE="${namespace}" bash "${repo_root}/infra/local/scripts/temporal-cli.sh" "$@"
}

version_registered() {
  temporal_cli worker deployment describe-version --deployment-name "${deployment}" \
    --build-id "${build_id}" -o json >/dev/null 2>&1
}

current_build_id() {
  temporal_cli worker deployment describe --name "${deployment}" -o json |
    jq -r '.routingConfig.currentVersionBuildID // empty'
}

deadline=$((SECONDS + wait_seconds))
until version_registered; do
  if ((SECONDS >= deadline)); then
    printf 'FALHA  a versão %s:%s não apareceu em %d s; o worker novo está no ar?\n' \
      "${deployment}" "${build_id}" "${wait_seconds}"
    exit 1
  fi
  sleep 3
done

temporal_cli worker deployment set-current-version --deployment-name "${deployment}" \
  --build-id "${build_id}" --yes >/dev/null
current="$(current_build_id)"
if [[ "${current}" != "${build_id}" ]]; then
  printf 'FALHA  a versão corrente de %s é %s, e não %s\n' "${deployment}" "${current:-nenhuma}" "${build_id}"
  exit 1
fi
printf 'ok     %s:%s é a versão corrente no namespace %s\n' "${deployment}" "${build_id}" "${namespace}"

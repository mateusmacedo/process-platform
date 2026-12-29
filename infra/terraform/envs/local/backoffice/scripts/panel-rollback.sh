#!/usr/bin/env bash
# Põe no ar a versão anterior do painel de produção, com a imagem que já está no
# ECR do Floci: sem build e sem mexer no BFF. Os arquivos estáticos dela saem da
# mesma imagem. A versão que sai vira a anterior, e rodar de novo desfaz a volta.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

previous="$(terraform output -raw panel_previous_image_tag)"
if [[ -z "${previous}" ]]; then
  echo "Não há versão anterior do painel para voltar." >&2
  exit 1
fi

bff_image_tag="$(terraform output -raw bff_image_tag)"
workspace_root="$(git rev-parse --show-toplevel)"
host_user="$(id -u):$(id -g)"
readonly publish_static="${workspace_root}/apps/frontend/backoffice/scripts/publish-static.mjs"

started="$(date +%s)"
node "${publish_static}" send "${previous}"
terraform apply -input=false -auto-approve \
  -var="panel_mode=production" \
  -var="panel_image_tag=${previous}" \
  -var="image_tag=${bff_image_tag}" \
  -var="workspace_root=${workspace_root}" \
  -var="host_user=${host_user}"
echo "painel: a versão ${previous} voltou ao ar em $(($(date +%s) - started)) s"
bash scripts/smoke.sh
node "${publish_static}" retire "${previous}"

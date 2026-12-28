#!/usr/bin/env bash
# Põe no ar a versão anterior do painel de produção, com a imagem que já está no
# ECR do Floci: sem build e sem mexer no BFF. A versão que sai vira a anterior,
# e rodar de novo desfaz a volta.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

previous="$(terraform output -raw panel_previous_image_tag)"
if [[ -z "${previous}" ]]; then
  echo "Não há versão anterior do painel para voltar." >&2
  exit 1
fi

TF_VAR_panel_mode=production
TF_VAR_panel_image_tag="${previous}"
TF_VAR_image_tag="$(terraform output -raw bff_image_tag)"
TF_VAR_workspace_root="$(git rev-parse --show-toplevel)"
TF_VAR_host_user="$(id -u):$(id -g)"
export TF_VAR_panel_mode TF_VAR_panel_image_tag TF_VAR_image_tag TF_VAR_workspace_root TF_VAR_host_user

started="$(date +%s)"
terraform apply -input=false -auto-approve
echo "painel: a versão ${previous} voltou ao ar em $(($(date +%s) - started)) s"
bash scripts/smoke.sh

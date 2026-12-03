#!/usr/bin/env bash
# Acorda o registry local do ECR quando já existe repositório. No Floci 2.6.0,
# apagar um repositório exige o registry no ar, e só as operações de imagem o
# sobem; depois de um `down`, ele só voltaria no próximo push. Sem repositório,
# não faz nada.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./_common.sh
source "$SCRIPT_DIR/_common.sh"

first_repository() {
  aws ecr describe-repositories --query 'repositories[0].repositoryName' --output text
}

wake_registry() {
  local repository
  repository=$(first_repository)
  if [[ -z "$repository" || "$repository" == "None" ]]; then
    log "nenhum repositório no ECR; o registry fica desligado"
    return 0
  fi
  try "acordar o registry do ECR pelo repositório ${repository}" \
    aws ecr list-images --repository-name "$repository" && log "registry do ECR no ar"
}

echo "=== 02-ecr-registry: registry local do ECR ==="
wake_registry || true
seed_finish 02-ecr-registry

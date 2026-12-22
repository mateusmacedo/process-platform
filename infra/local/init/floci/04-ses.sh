#!/usr/bin/env bash
# Verifica no SES do Floci o remetente fixo da plataforma, o único de onde o
# activity-worker envia e-mail (ADR 0044).
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./_common.sh
source "$SCRIPT_DIR/_common.sh"

# NOTE: o mesmo valor do ses_sender_address do infra-local-platform (SSM).
readonly SES_SENDER_ADDRESS="no-reply@process-platform.local"

# WHY: só a identidade de endereço envia no Floci; a que já existe (modo
# persistente) conta como verificada, para o seed ser idempotente.
verify_sender() {
  local address="$1" output
  if output=$(awsl sesv2 create-email-identity --email-identity "$address" 2>&1); then
    log "ses: identidade ${address}"
    return 0
  fi
  if [[ "$output" == *AlreadyExists* ]]; then
    log "ses: identidade ${address} (já existia)"
    return 0
  fi
  report_failure "verificar a identidade ${address} no SES falhou" "$output"
}

echo "=== 04-ses: remetente da plataforma no SES ==="
verify_sender "$SES_SENDER_ADDRESS"
seed_finish 04-ses

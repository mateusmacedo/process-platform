#!/usr/bin/env bash
# Publica no SSM o endereço e o namespace do servidor local do Temporal, que
# roda em container ao lado do Floci (ADR 0029). O endereço é o da rede
# playground-floci, onde o worker em container roda.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=./_common.sh
source "$SCRIPT_DIR/_common.sh"

readonly TEMPORAL_ADDRESS="temporal:7233"

echo "=== 03-temporal: contrato do servidor local do Temporal ==="
ssm_publish "temporal/frontend/address" "$TEMPORAL_ADDRESS"
ssm_publish "temporal/namespace/name" "${TEMPORAL_NAMESPACE:-playground-local}"
seed_finish 03-temporal

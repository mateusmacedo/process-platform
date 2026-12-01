#!/usr/bin/env bash
# Sobe o BFF no modo HTTP contra o Floci, na porta PORT (padrão 4020).
set -euo pipefail

cd "$(dirname "$0")/.."
source scripts/local-env.sh

exec go run ./cmd/backoffice-bff

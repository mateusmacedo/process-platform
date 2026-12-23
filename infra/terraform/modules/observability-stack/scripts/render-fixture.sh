#!/usr/bin/env bash
# Preenche o trace de teste com um id e o horário atual. Uso:
# render-fixture.sh <trace-id de 32 hexadecimais>
# WHY: sai numa linha só, porque o receptor de arquivo do Collector lê um trace
# por linha, e o arquivo de origem fica no formato do Biome.
set -euo pipefail

module_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly module_dir
readonly trace_id="${1:?uso: render-fixture.sh <trace-id>}"

start_seconds="$(date +%s)"
sed -e "s/__TRACE_ID__/${trace_id}/g" \
  -e "s/__START_NANOS__/$((start_seconds - 1))000000000/g" \
  -e "s/__END_NANOS__/${start_seconds}000000000/g" \
  "${module_dir}/tests/fixtures/trace.json" | jq -c .

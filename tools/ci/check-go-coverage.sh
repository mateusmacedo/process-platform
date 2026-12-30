#!/usr/bin/env bash
# Reprova o serviço Go com cobertura total abaixo da meta do projeto (ADR 0015).
# Lê o `coverage.out` que o alvo `test` de cada serviço grava; não roda teste.
#
# WHY: o `go test` não tem limite de cobertura próprio, e o Sonar mede em Go o total de statements.

set -euo pipefail

readonly MINIMUM=90

total_of() {
  local folder="$1"
  (cd "${folder}" && go tool cover -func=coverage.out) | awk '/^total:/ { sub("%", "", $3); print $3 }'
}

is_above_minimum() {
  local total="$1"
  awk -v total="${total}" -v minimum="${MINIMUM}" 'BEGIN { exit !(total > minimum) }'
}

failed=0
while read -r profile; do
  folder="$(dirname "${profile}")"
  total="$(total_of "${folder}")"
  echo "${folder}: cobertura de statements ${total}%"
  if ! is_above_minimum "${total}"; then
    echo "::error::${folder} com cobertura de ${total}%, abaixo da meta de mais de ${MINIMUM}%."
    failed=1
  fi
done < <(find apps packages infra -name coverage.out | sort)
exit "${failed}"

#!/usr/bin/env bash
# Lista as pastas de classes Java compiladas que o Sonar precisa para reconhecer os tipos.
# Uso: java-classes.sh <main|test>
#
# WHY: a lista fica num lugar só. Copiada em três, ela ficou só com `apps/`, e o Sonar analisava os
# serviços sem conhecer os tipos das bibliotecas de `packages/` (issue #297).

set -euo pipefail

folders_of() {
  local source_set="$1"
  find apps packages -type d -name node_modules -prune -o -type d -path "*/build/classes/java/${source_set}" -print
}

case "${1:-}" in
  main) folders_of main | sort ;;
  test) { folders_of test && folders_of testFixtures; } | sort ;;
  *)
    sed -n '3s/^# //p' "$0" >&2
    exit 2
    ;;
esac

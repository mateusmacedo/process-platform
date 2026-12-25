#!/usr/bin/env bash
# Imprime quantos projetos o `nx show projects` devolve com os argumentos dados.
# WHY: a contagem que não é um número não pode virar "nenhum projeto"; a lista vem do
# `list-projects.sh`, que derruba o passo quando o Nx não a devolve.

set -euo pipefail

projects="$(bash "$(dirname "$0")/list-projects.sh" "$@")"
jq 'length' <<<"${projects}"

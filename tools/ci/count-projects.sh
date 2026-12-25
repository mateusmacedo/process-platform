#!/usr/bin/env bash
# Imprime quantos projetos o `nx show projects` devolve com os argumentos dados.
# WHY: num `nx ... | jq` no passo do workflow, a falha do `nx` some (o Actions
# roda sem `pipefail`) e a contagem vazia vira "nenhum projeto": job verde sem
# rodar nada.

set -euo pipefail

projects="$(pnpm exec nx show projects "$@" --json)"
count="$(jq 'length' <<<"${projects}")"

if ! [[ "${count}" =~ ^[0-9]+$ ]]; then
  echo "::error::o Nx não devolveu a lista de projetos (argumentos: $*); a contagem veio '${count}'" >&2
  exit 1
fi

echo "${count}"

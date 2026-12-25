#!/usr/bin/env bash
# Imprime, em JSON, os projetos que o `nx show projects` devolve com os argumentos dados.
# WHY: o plugin do Gradle às vezes estoura o tempo ao montar o grafo do Nx, e o `nx` falha. Num
# `nx ... | jq` do workflow a falha some e a lista vazia vira "nenhum projeto". Aqui ela ganha
# outra tentativa, com os daemons do Gradle parados, e, se continuar, derruba o passo.

set -euo pipefail

readonly ATTEMPTS=2

list_once() {
  local projects
  projects="$(pnpm exec nx show projects "$@" --json)" || return 1
  jq -e 'type == "array"' <<<"${projects}" >/dev/null || return 1
  echo "${projects}"
}

for attempt in $(seq 1 "${ATTEMPTS}"); do
  if list_once "$@"; then
    exit 0
  fi
  echo "::warning::o Nx não devolveu a lista de projetos (tentativa ${attempt} de ${ATTEMPTS}; argumentos: $*)" >&2
  ./gradlew --stop >/dev/null 2>&1 || true
done

echo "::error::o Nx não devolveu a lista de projetos em ${ATTEMPTS} tentativas (argumentos: $*)" >&2
exit 1

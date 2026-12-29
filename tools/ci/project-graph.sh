#!/usr/bin/env bash
# Monta o grafo do Nx antes dos outros passos, com limite de tempo e nova tentativa.
#
# WHY: o `nxProjectGraph`, a tarefa do Gradle que o @nx/gradle roda para montar o grafo, às vezes trava
# (issue #295), e o plugin só desiste depois de 10 minutos, reprovando o job inteiro. Montado aqui, o
# grafo fica em `.nx/workspace-data` e os passos seguintes não chamam o Gradle de novo.
# NOTE: quando trava, o log leva o estado das threads do Gradle, para achar a causa.

set -euo pipefail

readonly ATTEMPTS=3
readonly LIMIT_SECONDS=180
readonly SECONDS_TO_DUMP=10

print_gradle_threads() {
  local pid
  for pid in $(pgrep -f 'org.gradle.launcher.daemon' || true); do
    echo "::group::Threads do Gradle (processo ${pid})"
    jstack "${pid}" || true
    echo '::endgroup::'
  done
}

# WHY: o `sleep` do vigia seguraria a saída do passo do CI depois de o vigia parar.
stop_watcher() {
  local watcher="$1"
  pkill -P "${watcher}" 2>/dev/null || true
  kill "${watcher}" 2>/dev/null || true
}

build_graph() {
  local watcher status=0
  (sleep "${LIMIT_SECONDS}" && print_gradle_threads) &
  watcher=$!
  NX_GRADLE_PROJECT_GRAPH_TIMEOUT=$((LIMIT_SECONDS + SECONDS_TO_DUMP)) pnpm exec nx show projects >/dev/null || status=$?
  stop_watcher "${watcher}"
  return "${status}"
}

for ((attempt = 1; attempt <= ATTEMPTS; attempt++)); do
  if build_graph; then
    echo "grafo do Nx montado na tentativa ${attempt}"
    exit 0
  fi
  echo "::warning::o grafo do Nx não ficou pronto na tentativa ${attempt} de ${ATTEMPTS}"
  ./gradlew --stop || true
done

echo "::error::o grafo do Nx não ficou pronto depois de ${ATTEMPTS} tentativas"
exit 1

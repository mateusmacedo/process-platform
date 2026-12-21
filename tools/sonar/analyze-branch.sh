#!/usr/bin/env bash
# Análise do Sonar na máquina, só sobre o delta da entrega (rule `local-ci-first`,
# 20/12/2026): testes com cobertura dos projetos afetados, análise dos arquivos
# alterados desde a `origin/main` como PR no SonarQube Cloud e conferência das
# metas no commit (check-pull-request.sh). A análise completa é do CI. Sem
# arquivo do delta no `sonar.sources`, diz por quê e sai com sucesso.

# WHY: o plano gratuito do SonarQube Cloud só deixa ler a análise da `main` e
# a de PR; a de outra branch é recusada ("not allowed to access data from non
# main branches", 16/12/2026), e o PR precisa existir no GitHub ("Could not
# find the pullrequest"). Por isso a branch vai como PR: o rascunho aberto
# antes da esteira (rule local-ci-first), achado pelo gh ou informado em
# --pull-request.
# Uso, pela trava e pelo heavy-run, com 6 GB autorizados pelo mantenedor só
# para esta análise (16/12/2026; o padrão do heavy-run é 4 GB):
#   HEAVY_RUN_MEM=6G heavy-run 'bash tools/sonar/analyze-branch.sh [--analysis-only] [--pull-request <chave>]'
# O --analysis-only pula os testes e reaproveita os relatórios de cobertura já
# gravados; vale só quando o código testado não mudou depois deles.
set -euo pipefail

readonly token_file="${HOME}/.config/sonar/token"
readonly host="${SONAR_HOST_URL:-https://sonarcloud.io}"
readonly properties_file="sonar-project.properties"
readonly delta_settings_file=".scannerwork/delta-scope.properties"
readonly minimum_go_coverage=90
# WHY: o heavy-run limita cada comando a 4 GB; sem teto, a JVM do scanner e o
# Node da análise de JavaScript e TypeScript passam disso juntos (15/12/2026).
readonly scanner_heap="-Xmx1g"
readonly node_max_space_mb=2048

# WHY: o token vem do arquivo fora do repositório e segue só pelo ambiente,
# para não aparecer na linha de comando nem em log.
load_token() {
  if [[ -n "${SONAR_TOKEN:-}" ]]; then
    return
  fi
  if [[ ! -r "${token_file}" ]]; then
    echo "Sem token: crie ${token_file} (permissão 600) ou defina SONAR_TOKEN." >&2
    exit 1
  fi
  SONAR_TOKEN="$(<"${token_file}")"
  export SONAR_TOKEN
}

# NOTE: a análise vale para o commit; o `.vscode/` é do mantenedor e fica fora.
require_committed_tree() {
  if [[ -n "$(git status --porcelain --untracked-files=no -- . ':!.vscode')" ]]; then
    echo "Há alteração sem commit: a análise precisa refletir o commit analisado." >&2
    exit 1
  fi
}

# NOTE: os valores de uma propriedade do sonar-project.properties, um por linha.
property_values() {
  local key="$1"
  awk -F= -v key="${key}" '$1 == key { print $2 }' "${properties_file}" | tr ',' '\n'
}

# NOTE: os arquivos do delta que casam com as pathspecs do git, um por linha.
# Arquivo apagado fica fora, porque não há o que analisar nele, e link simbólico
# também: os de `.claude/` levam a pastas de `.agents/`, e o scanner recebe só
# arquivo de verdade.
delta_files() {
  local base="$1"
  shift
  local file
  git diff --name-only --no-renames --diff-filter=d "${base}" HEAD -- "$@" | while IFS= read -r file; do
    if [[ ! -L "${file}" ]]; then
      echo "${file}"
    fi
  done
}

within_directories() {
  local file directory
  while IFS= read -r file; do
    for directory in "$@"; do
      if [[ "${file}" == "${directory}/"* ]]; then
        echo "${file}"
        break
      fi
    done
  done
}

# NOTE: o que a análise de fato lê do delta, pelos padrões do
# sonar-project.properties em pathspec do git: as fontes fora do
# `sonar.exclusions` e os testes do `sonar.test.inclusions` nas pastas do
# `sonar.tests`.
analyzable_delta() {
  local base="$1"
  local source_directories=() test_directories=() excluded=() included=()
  mapfile -t source_directories < <(property_values sonar.sources)
  mapfile -t test_directories < <(property_values sonar.tests)
  mapfile -t excluded < <(property_values sonar.exclusions | sed 's/^/:(exclude,glob)/')
  mapfile -t included < <(property_values sonar.test.inclusions | sed 's/^/:(glob)/')
  delta_files "${base}" "${source_directories[@]}" "${excluded[@]}"
  delta_files "${base}" "${included[@]}" | within_directories "${test_directories[@]}"
}

count_files() {
  local files="$1"
  tr ',' '\n' <<<"${files}" | grep -c .
}

projects_with_tests() {
  pnpm exec nx show projects --withTarget test "$@" --json | jq -r 'join(",")'
}

# NOTE: o `test` do Gradle compila o projeto e as dependências dele, o bytecode
# que a análise dos arquivos do delta precisa; sem projeto Java afetado, nada do
# Gradle roda.
run_java_tests() {
  local projects="$1"
  if [[ -z "${projects}" ]]; then
    return
  fi
  local tasks=()
  mapfile -t tasks < <(tr ',' '\n' <<<"${projects}" | sed 's/.*/:&:test/')
  ./gradlew --no-daemon -Pcoverage "${tasks[@]}"
}

run_go_tests() {
  local projects="$1"
  if [[ -z "${projects}" ]]; then
    return
  fi
  pnpm exec nx run contracts:sync-go
  local project root total
  for project in ${projects//,/ }; do
    root="$(pnpm exec nx show project "${project}" --json | jq -r '.root')"
    (cd "${root}" && go test -race -coverprofile=coverage.out ./...)
    total="$(cd "${root}" && go tool cover -func=coverage.out | awk '/^total:/ { sub("%", "", $3); print $3 }')"
    echo "${project}: cobertura de statements ${total}%"
    if ! awk -v total="${total}" -v minimum="${minimum_go_coverage}" 'BEGIN { exit !(total > minimum) }'; then
      echo "${project} com cobertura de ${total}%, abaixo da meta de mais de ${minimum_go_coverage}%." >&2
      exit 1
    fi
  done
}

run_typescript_tests() {
  local projects="$1"
  if [[ -z "${projects}" ]]; then
    return
  fi
  pnpm exec nx run-many -t test -p "${projects}" -- --coverage.enabled --coverage.reporter=lcov
}

# WHY: o Vitest grava no lcov os caminhos relativos ao projeto, e o SonarQube
# os resolve a partir da raiz do repositório (o mesmo ajuste do `sonar.yml`).
# Só os relatórios gravados nesta execução: os dos projetos que não rodaram são
# de execuções anteriores e podem já ter o prefixo.
anchor_lcov_paths() {
  local since="$1"
  local report root
  find apps packages tools -path '*/test-output/vitest/coverage/lcov.info' -newermt "@${since}" | while read -r report; do
    root="${report%/test-output/vitest/coverage/lcov.info}"
    sed -i "s#^SF:\([^/]\)#SF:${root}/\1#" "${report}"
  done
}

# WHY: as listas do delta vão num arquivo de configuração, e não na linha de
# comando, porque o Linux limita cada argumento a 128 KiB (cerca de 1.500
# caminhos). É a cópia do sonar-project.properties com o `sonar.sources` e o
# `sonar.tests` do delta no fim, onde a última ocorrência da chave vale; o
# `sonar.exclusions` e o `sonar.test.inclusions` seguem separando fonte de
# teste. Com o delta só em `infra/`, o `sonar.tests` vai vazio, sem teste. O
# arquivo fica na pasta de trabalho do scanner, que o git ignora e o scanner
# limpa depois de lê-lo.
write_delta_settings() {
  local sources="$1" tests="$2"
  mkdir -p "$(dirname "${delta_settings_file}")"
  {
    cat "${properties_file}"
    echo "sonar.sources=${sources}"
    echo "sonar.tests=${tests}"
  } >"${delta_settings_file}"
}

# WHY: na máquina há worktrees em `.claude/worktrees` e restos em `tmp/`, que o
# checkout do CI não tem; sem a lista, a análise de TypeScript abre os
# tsconfig deles (106 em 16/12/2026) e estoura a memória.
analyze() {
  local branch="$1" pull_request="$2"
  local binaries test_binaries libraries go_reports tsconfigs
  binaries="$(find apps -type d -path '*/build/classes/java/main' | sort | paste -sd, -)"
  test_binaries="$(find apps -type d -path '*/build/classes/java/test' | sort | paste -sd, -)"
  libraries="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/**/*.jar"
  go_reports="$(find apps -name coverage.out | sort | paste -sd, -)"
  tsconfigs="$(git ls-files -- ':(glob)**/tsconfig.json' | paste -sd, -)"
  SONAR_SCANNER_JAVA_OPTS="${scanner_heap}" sonar-scanner \
    -Dproject.settings="${delta_settings_file}" \
    -Dsonar.host.url="${host}" \
    -Dsonar.javascript.node.maxspace="${node_max_space_mb}" \
    -Dsonar.pullrequest.key="${pull_request}" \
    -Dsonar.pullrequest.branch="${branch}" \
    -Dsonar.pullrequest.base=main \
    -Dsonar.java.binaries="${binaries}" \
    -Dsonar.java.test.binaries="${test_binaries}" \
    -Dsonar.java.libraries="${libraries}" \
    -Dsonar.java.test.libraries="${libraries}" \
    -Dsonar.go.coverage.reportPaths="${go_reports}" \
    -Dsonar.typescript.tsconfigPaths="${tsconfigs}" \
    -Dsonar.qualitygate.wait=true \
    -Dsonar.qualitygate.timeout=600
}

pull_request_of_branch() {
  gh pr view --json number --jq '.number' 2>/dev/null || true
}

main_checked_out_elsewhere() {
  git worktree list --porcelain | grep -qx 'branch refs/heads/main'
}

require_current_main() {
  if [[ "$(git rev-parse main)" != "$(git rev-parse origin/main)" ]]; then
    echo "A main local difere da origin/main e está aberta em outra worktree: atualize-a lá (git merge --ff-only origin/main)." >&2
    exit 1
  fi
}

# NOTE: o scanner compara a branch com a `main` local para achar o código novo.
# WHY: o git recusa buscar para a `main` aberta em outra worktree; ali, a análise
# só confere que a `main` local já é a `origin/main`, sem mexer naquele checkout.
refresh_main() {
  git fetch --quiet origin main
  if [[ "$(git rev-parse --abbrev-ref HEAD)" == "main" ]]; then
    return
  fi
  if main_checked_out_elsewhere; then
    require_current_main
    return
  fi
  git fetch --quiet origin main:main
}

main() {
  local mode="" pull_request=""
  while [[ $# -gt 0 ]]; do
    local option="$1" value="${2:-}"
    case "${option}" in
      --analysis-only) mode="analysis-only" ;;
      --pull-request)
        pull_request="${value:?informe a chave do PR}"
        shift
        ;;
      *)
        echo "Opção desconhecida: ${option}" >&2
        exit 1
        ;;
    esac
    shift
  done
  cd "$(git rev-parse --show-toplevel)"
  require_committed_tree
  refresh_main
  local base source_directories=() test_directories=() sources tests
  base="$(git merge-base origin/main HEAD)"
  mapfile -t source_directories < <(property_values sonar.sources)
  mapfile -t test_directories < <(property_values sonar.tests)
  if [[ "${#source_directories[@]}" -eq 0 || "${#test_directories[@]}" -eq 0 ]]; then
    echo "O ${properties_file} precisa de sonar.sources e de sonar.tests para limitar o delta." >&2
    exit 1
  fi
  if [[ -z "$(analyzable_delta "${base}")" ]]; then
    echo "Sem escopo para a análise local: nenhum arquivo alterado desde ${base:0:9} é lido pela análise (fonte em ${source_directories[*]} fora do sonar.exclusions, ou teste do sonar.test.inclusions). A análise completa fica com o CI."
    return
  fi
  sources="$(delta_files "${base}" "${source_directories[@]}" | paste -sd, -)"
  tests="$(delta_files "${base}" "${test_directories[@]}" | paste -sd, -)"
  load_token
  export NX_DAEMON=false GRADLE_OPTS=-Dorg.gradle.daemon=false
  local affected=(--affected "--base=${base}" --head=HEAD)
  local branch revision java go typescript
  branch="$(git rev-parse --abbrev-ref HEAD)"
  revision="$(git rev-parse HEAD)"
  java="$(projects_with_tests "${affected[@]}" -p 'tag:stack:java')"
  go="$(projects_with_tests "${affected[@]}" -p 'tag:stack:go')"
  typescript="$(projects_with_tests "${affected[@]}" -p '*' '!tag:stack:java' '!tag:stack:go' '!tag:scope:infra')"
  echo "Delta desde ${base:0:9}: $(count_files "${sources}") arquivo(s) nas pastas do sonar.sources; projetos afetados com teste: java=[${java}] go=[${go}] typescript=[${typescript}]."
  if [[ "${mode}" != "analysis-only" ]]; then
    local tests_started
    tests_started="$(date +%s)"
    run_java_tests "${java}"
    run_go_tests "${go}"
    run_typescript_tests "${typescript}"
    anchor_lcov_paths "${tests_started}"
  fi
  if [[ -z "${pull_request}" ]]; then
    pull_request="$(pull_request_of_branch)"
  fi
  if [[ -z "${pull_request}" ]]; then
    echo "Sem PR para esta branch: informe a chave com --pull-request." >&2
    exit 1
  fi
  write_delta_settings "${sources}" "${tests}"
  analyze "${branch}" "${pull_request}"
  bash tools/sonar/check-pull-request.sh "${pull_request}" "${revision}"
}

main "$@"

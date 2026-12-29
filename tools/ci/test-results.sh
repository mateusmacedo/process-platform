#!/usr/bin/env bash
# Leva o resultado dos testes de um job ao outro, para a análise do Sonar não testar nem compilar.
# Uso:
#   test-results.sh pack-coverage <pasta>   guarda os relatórios de cobertura
#   test-results.sh pack-java <pasta>       guarda o bytecode e as bibliotecas do Java
#   test-results.sh unpack <pasta>          devolve os relatórios e o bytecode ao lugar de origem e
#                                           abre as bibliotecas em <pasta>/libraries
#
# WHY: em `tar`, porque o artefato do GitHub perde o caminho comum e os arquivos ocultos.

set -euo pipefail

readonly LCOV="test-output/vitest/coverage/lcov.info"
readonly GRADLE_JARS="${GRADLE_USER_HOME:-${HOME}/.gradle}/caches/modules-2/files-2.1"

usage() {
  sed -n '3,7s/^# \{0,1\}//p' "$0" >&2
  exit 2
}

# WHY: o Vitest grava os caminhos relativos ao projeto, e o Sonar os resolve a partir da raiz do
# repositório. O caminho que já tem o prefixo fica como está, para a repetição não mudar nada.
use_paths_from_root() {
  local report project
  while read -r report; do
    project="${report%/"${LCOV}"}"
    sed -i -e "\#^SF:${project}/#b" -e "s#^SF:\([^/]\)#SF:${project}/\1#" "${report}"
  done < <(find apps packages tools -path "*/${LCOV}")
}

coverage_reports() {
  find apps packages tools \
    \( -path "*/${LCOV}" -o -path '*/build/reports/jacoco/test/jacocoTestReport.xml' -o -name coverage.out \) \
    -not -path '*/node_modules/*'
}

pack_coverage() {
  local folder="$1"
  use_paths_from_root
  coverage_reports | sort | tar -cf "${folder}/coverage.tar" -T -
  echo "relatórios de cobertura guardados: $(tar -tf "${folder}/coverage.tar" | wc -l)"
}

pack_java() {
  local folder="$1"
  find apps -type d \( -path '*/build/classes/java/main' -o -path '*/build/classes/java/test' \) |
    sort | tar -cf "${folder}/bytecode.tar" -T -
  (cd "${GRADLE_JARS}" && find . -name '*.jar') | tar -cf "${folder}/libraries.tar" -C "${GRADLE_JARS}" -T -
}

# WHY: a cobertura guardada pode ter relatório de um projeto que já saiu do repositório.
reports_of_existing_projects() {
  local archive="$1" report project
  tar -tf "${archive}" | while read -r report; do
    project="${report%%/test-output/*}"
    project="${project%%/build/reports/*}"
    project="${project%/coverage.out}"
    if [[ -d "${project}" ]]; then
      echo "${report}"
    fi
  done
}

unpack() {
  local folder="$1"
  reports_of_existing_projects "${folder}/coverage.tar" | tar -xf "${folder}/coverage.tar" -T -
  if [[ -f "${folder}/bytecode.tar" ]]; then
    tar -xf "${folder}/bytecode.tar"
  fi
  if [[ -f "${folder}/libraries.tar" ]]; then
    mkdir -p "${folder}/libraries"
    tar -xf "${folder}/libraries.tar" -C "${folder}/libraries"
  fi
}

[[ $# -eq 2 ]] || usage
mkdir -p "$2"
case "$1" in
  pack-coverage) pack_coverage "$2" ;;
  pack-java) pack_java "$2" ;;
  unpack) unpack "$2" ;;
  *) usage ;;
esac

#!/usr/bin/env bash
# Cache das dependências do Go e do Gradle: a esteira só lê, e só a main grava (ADR 0015).
# Uso:
#   dependency-cache.sh prefix <go|gradle>                      começo da chave, tirado dos arquivos de trava
#   dependency-cache.sh pack <go|gradle> <chave lida> <pasta>   separa as dependências, se o job baixou alguma nova
#   dependency-cache.sh unpack <pasta>                          devolve as dependências ao lugar e escreve <linguagem>-key=<chave>
#
# WHY: o cache gravado num PR só serve ao próprio PR, e a main não repete o que o PR provou. Por isso o
# PR separa o que baixou e compilou, e a main só grava.
# WHY: o GitHub não regrava uma chave que já existe. O fim da chave é o hash da lista de dependências
# baixadas, e um cache parcial dá lugar ao mais completo assim que alguém baixa o que faltava.

set -euo pipefail

usage() {
  sed -n '3,6s/^# \{0,1\}//p' "$0" >&2
  exit 2
}

lock_files() {
  case "$1" in
    go) git ls-files '*go.mod' '*go.sum' ;;
    gradle) git ls-files '*gradle.lockfile' 'gradle/wrapper/gradle-wrapper.properties' ;;
    *) usage ;;
  esac
}

cached_folders() {
  case "$1" in
    go) printf '%s\n' go/pkg/mod .cache/go-build ;;
    gradle) printf '%s\n' .gradle/caches .gradle/wrapper ;;
    *) usage ;;
  esac
}

downloaded_dependencies() {
  case "$1" in
    go) find "${HOME}/go/pkg/mod/cache/download" -name '*.zip' 2>/dev/null ;;
    gradle) find "${HOME}/.gradle/caches/modules-2/files-2.1" -type f 2>/dev/null ;;
    *) usage ;;
  esac
}

short_hash() {
  sha256sum | cut -c1-16
}

key_prefix() {
  local language="$1"
  echo "${language}-dependencies-${ImageOS:-local}-$(lock_files "${language}" | sort | xargs sha256sum | short_hash)-"
}

# WHY: o resultado de teste que o Go guarda não é dependência, e o daemon do Gradle muda os arquivos
# enquanto está no ar.
settle() {
  case "$1" in
    go) go clean -testcache ;;
    gradle) ./gradlew --stop >/dev/null ;;
    *) usage ;;
  esac
}

pack() {
  local language="$1" restored="$2" folder="$3" downloaded key
  downloaded="$(downloaded_dependencies "${language}" | sort || true)"
  if [[ -z "${downloaded}" ]]; then
    echo "${language}: este job não baixou dependência"
    return
  fi
  key="$(key_prefix "${language}")$(short_hash <<<"${downloaded}")"
  if [[ "${key}" == "${restored}" ]]; then
    echo "${language}: o cache lido já tem tudo (${restored})"
    return
  fi
  settle "${language}"
  mkdir -p "${folder}"
  cached_folders "${language}" | tar --zstd -cf "${folder}/${language}.tar.zst" -C "${HOME}" -T -
  echo "${key}" >"${folder}/${language}.key"
  echo "${language}: dependências separadas para a main gravar em ${key} ($(du -h "${folder}/${language}.tar.zst" | cut -f1))"
}

unpack() {
  local folder="$1" archive language key summary="Nenhuma dependência nova para guardar."
  for archive in "${folder}"/*.tar.zst; do
    [[ -f "${archive}" ]] || continue
    language="$(basename "${archive}" .tar.zst)"
    key="$(<"${folder}/${language}.key")"
    tar --zstd -xf "${archive}" -C "${HOME}"
    echo "${language}-key=${key}"
    summary="Dependências guardadas no cache da main."
  done
  echo "${summary}" >>"${GITHUB_STEP_SUMMARY:-/dev/stderr}"
}

case "${1:-}" in
  prefix) key_prefix "${2:?}" ;;
  pack) pack "${2:?}" "${3-}" "${4:?}" ;;
  unpack) unpack "${2:?}" ;;
  *) usage ;;
esac

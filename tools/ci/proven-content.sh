#!/usr/bin/env bash
# Diz se a esteira já verificou exatamente este conteúdo da main, para nada rodar de novo (ADR 0015).
# Uso: proven-content.sh [commit anterior da main]
# Saída, em chave=valor:
#   verified           true quando nenhum teste precisa rodar
#   scope              o que a esteira roda quando precisa rodar: affected ou all
#   tests-run          execução verde, em geral a do PR, que guardou os testes deste conteúdo
#   coverage-run       execução da main que guardou a cobertura do projeto inteiro
#   coverage-artifact  nome do artefato dessa cobertura
#
# WHY: a chave é a árvore do git, que identifica o conteúdo; o merge por rebase troca só o SHA.
# WHY: a falha da API do GitHub vira "não achei", e a esteira roda inteira, em vez de pular o que ninguém provou.

set -euo pipefail

readonly BEFORE="${1:-}"
readonly API="repos/${GITHUB_REPOSITORY:?}/actions"

tree_of() {
  local commit="$1"
  git rev-parse --verify --quiet "${commit}^{tree}"
}

# WHY: o artefato de um PR vindo de fork não prova nada: quem o gerou controla o conteúdo dele.
runs_with_artifact() {
  local artifact="$1" origin="${2:-true}"
  gh api "${API}/artifacts?name=${artifact}&per_page=100" --jq "
    .artifacts[]
    | select(.expired | not)
    | .workflow_run
    | select(.head_repository_id == .repository_id)
    | select(${origin})
    | .id"
}

is_green() {
  local run="$1" conclusion
  conclusion="$(gh api "${API}/runs/${run}" --jq '.conclusion')"
  [[ "${conclusion}" == success ]]
}

# NOTE: cada grupo do job `verify` guarda um artefato; numa execução verde, achar um é achar todos.
find_tests_run() {
  local run
  for run in $(runs_with_artifact "tests-${HEAD_TREE}-java"); do
    if is_green "${run}"; then
      echo "${run}"
      return
    fi
  done
}

# WHY: só a main guarda a cobertura do projeto inteiro; o PR guarda a dos afetados.
find_coverage() {
  local tree run
  for tree in "${HEAD_TREE}" "$(tree_of "${BEFORE}")"; do
    [[ -n "${tree}" ]] || continue
    run="$(runs_with_artifact "coverage-${tree}" '.head_branch == "main"' | sed -n 1p)"
    if [[ -n "${run}" ]]; then
      echo "${run} coverage-${tree}"
      return
    fi
  done
}

summarize() {
  local message="$1"
  echo "${message}" >>"${GITHUB_STEP_SUMMARY:-/dev/stderr}"
}

HEAD_TREE="$(tree_of HEAD)"
readonly HEAD_TREE
tests_run="$(find_tests_run || true)"
coverage="$(find_coverage || true)"
coverage_run="${coverage%% *}"
coverage_artifact="${coverage##* }"

verified=false
scope=affected
if [[ -z "${coverage_run}" ]]; then
  scope=all
  summarize "Sem a cobertura do projeto inteiro guardada: a esteira testa tudo uma vez e volta a guardá-la."
elif [[ -z "${tests_run}" ]]; then
  summarize "Conteúdo ainda não verificado por uma execução verde: a esteira roda nos projetos afetados."
else
  verified=true
  summarize "Conteúdo já verificado na [execução ${tests_run}](https://github.com/${GITHUB_REPOSITORY}/actions/runs/${tests_run}): nada roda de novo."
fi

echo "verified=${verified}"
echo "scope=${scope}"
echo "tests-run=${tests_run}"
echo "coverage-run=${coverage_run}"
echo "coverage-artifact=${coverage_artifact}"

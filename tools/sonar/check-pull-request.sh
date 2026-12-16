#!/usr/bin/env bash
# Confere no SonarQube Cloud a análise de um PR contra as metas do ADR 0015
# e da rule `local-ci-first`: gate OK, as notas do código novo em A, cobertura
# do código novo acima de 90%, duplicação até 3%, nenhum achado aberto, nenhum
# hotspot a revisar e a análise feita no commit informado.
# Uso: check-pull-request.sh <chave do PR> <revisão>
set -euo pipefail

readonly pull_request="${1:?informe a chave do PR, por exemplo 40}"
readonly revision="${2:?informe o commit analisado}"
readonly project="${SONAR_PROJECT_KEY:-mateusmacedo_process-platform}"
readonly host="${SONAR_HOST_URL:-https://sonarcloud.io}"
readonly min_new_coverage=90
readonly max_new_duplication=3

: "${SONAR_TOKEN:?SONAR_TOKEN não definido}"

# WHY: o token vai num arquivo de configuração do curl lido pela entrada
# padrão, e não na linha de comando, para não aparecer na lista de processos.
sonar_get() {
  local path="$1"
  printf 'header = "Authorization: Bearer %s"\n' "${SONAR_TOKEN}" |
    curl -fsS --proto '=https' --max-time 30 --retry 3 -K - "${host}${path}"
}

problems=()

check_analyzed_commit() {
  local analyzed
  analyzed="$(sonar_get "/api/project_pull_requests/list?project=${project}" |
    jq -r --arg key "${pull_request}" '.pullRequests[] | select(.key == $key) | .commit.sha // ""')"
  if [[ "${analyzed}" != "${revision}" ]]; then
    problems+=("a análise do PR ${pull_request} é do commit '${analyzed:-nenhum}', e não de ${revision}")
  fi
}

check_pull_request_gate() {
  local gate
  gate="$(sonar_get "/api/qualitygates/project_status?projectKey=${project}&pullRequest=${pull_request}" |
    jq -r '.projectStatus.status')"
  echo "quality gate do PR: ${gate}"
  if [[ "${gate}" != "OK" ]]; then
    problems+=("quality gate do PR ${gate}")
  fi
}

check_new_code() {
  local keys='new_reliability_rating,new_security_rating,new_maintainability_rating,new_security_review_rating,new_coverage,new_duplicated_lines_density'
  local values
  values="$(sonar_get "/api/measures/component?component=${project}&pullRequest=${pull_request}&metricKeys=${keys}" |
    jq -r '.component.measures[] | "\(.metric)=\(.periods[0].value // .period.value // .value)"')"
  local key value
  while IFS='=' read -r key value; do
    [[ -n "${key}" ]] || continue
    echo "${key}: ${value}"
    case "${key}" in
      *_rating)
        [[ "${value}" == "1" || "${value}" == "1.0" ]] || problems+=("${key} não é A (${value})")
        ;;
      new_coverage)
        awk -v value="${value}" -v floor="${min_new_coverage}" 'BEGIN { exit !(value > floor) }' ||
          problems+=("cobertura do código novo ${value}% não passa de ${min_new_coverage}%")
        ;;
      new_duplicated_lines_density)
        awk -v value="${value}" -v ceiling="${max_new_duplication}" 'BEGIN { exit !(value <= ceiling) }' ||
          problems+=("duplicação do código novo ${value}% acima de ${max_new_duplication}%")
        ;;
      *)
        problems+=("métrica inesperada na resposta: ${key}")
        ;;
    esac
  done <<<"${values}"
}

check_open_findings() {
  local issues hotspots
  issues="$(sonar_get "/api/issues/search?componentKeys=${project}&pullRequest=${pull_request}&issueStatuses=OPEN,CONFIRMED&ps=1" |
    jq -r '.paging.total')"
  hotspots="$(sonar_get "/api/hotspots/search?projectKey=${project}&pullRequest=${pull_request}&status=TO_REVIEW&ps=1" |
    jq -r '.paging.total')"
  echo "achados abertos: ${issues}; hotspots a revisar: ${hotspots}"
  [[ "${issues}" == "0" ]] || problems+=("${issues} achado(s) aberto(s) no PR")
  [[ "${hotspots}" == "0" ]] || problems+=("${hotspots} hotspot(s) a revisar no PR")
}

check_analyzed_commit
check_pull_request_gate
check_new_code
check_open_findings

if [[ "${#problems[@]}" -gt 0 ]]; then
  for problem in "${problems[@]}"; do
    echo "::error::${problem}"
  done
  exit 1
fi
echo "metas do SonarQube atendidas no PR ${pull_request}"

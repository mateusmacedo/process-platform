#!/usr/bin/env bash
# Confere o painel em desenvolvimento no Floci (ADR 0050): a tela de entrada
# responde pela origem do navegador, e o BFF responde pelo rewrite do painel
# (sem sessão, /auth/session devolve 401). A primeira compilação do next dev
# demora; o script espera até o prazo.
set -euo pipefail

readonly panel_url="${PANEL_URL:-https://localhost:3000}"
readonly deadline_seconds="${SMOKE_TIMEOUT_SECONDS:-300}"

# WHY: o certificado do listener é o autoassinado de localhost do L1; o smoke
# confere o caminho, e não a cadeia de confiança.
panel_status() {
  local path="$1"
  curl -ksS -o /dev/null -w '%{http_code}' --max-time 60 "${panel_url}${path}" || true
}

started="$(date +%s)"
until [[ "$(panel_status /entrar)" == "200" ]]; do
  if (($(date +%s) - started > deadline_seconds)); then
    echo "O painel não respondeu 200 em ${panel_url}/entrar em ${deadline_seconds} s." >&2
    exit 1
  fi
  sleep 5
done
echo "painel: ${panel_url}/entrar respondeu 200 em $(($(date +%s) - started)) s"

session_status="$(panel_status /auth/session)"
if [[ "${session_status}" != "401" ]]; then
  echo "O BFF pelo painel devolveu ${session_status} em /auth/session sem sessão, e não 401." >&2
  exit 1
fi
echo "bff: ${panel_url}/auth/session sem sessão respondeu 401"

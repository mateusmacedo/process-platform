#!/usr/bin/env bash
# Confere o painel em desenvolvimento no Floci (ADR 0050): a tela de entrada
# responde pela origem do navegador em toda requisição, e o BFF responde pelo
# rewrite do painel (sem sessão, /auth/session devolve 401). A primeira
# compilação do next dev demora; o script espera até o prazo.
set -euo pipefail

readonly panel_url="${PANEL_URL:-https://localhost:3000}"
readonly deadline_seconds="${SMOKE_TIMEOUT_SECONDS:-300}"
readonly required_streak=20

# WHY: o certificado do listener é o autoassinado de localhost do L1; o smoke
# confere o caminho, e não a cadeia de confiança.
panel_status() {
  local path="$1"
  curl -ksS -o /dev/null -w '%{http_code}' --max-time 60 "${panel_url}${path}" || true
}

# WHY: o balanceador alterna entre os alvos do grupo, então uma resposta 200 não
# prova o painel no ar: com um alvo errado no grupo, metade dos pedidos falha.
panel_answers_every_time() {
  local attempt
  for ((attempt = 1; attempt <= required_streak; attempt++)); do
    last_status="$(panel_status /entrar)"
    if [[ "${last_status}" != "200" ]]; then
      return 1
    fi
  done
}

last_status="sem resposta"
started="$(date +%s)"
until panel_answers_every_time; do
  if (($(date +%s) - started > deadline_seconds)); then
    echo "O painel não respondeu 200 em ${required_streak} pedidos seguidos a ${panel_url}/entrar em ${deadline_seconds} s; a última resposta foi ${last_status}." >&2
    exit 1
  fi
  sleep 5
done
echo "painel: ${panel_url}/entrar respondeu 200 em ${required_streak} pedidos seguidos, em $(($(date +%s) - started)) s"

session_status="$(panel_status /auth/session)"
if [[ "${session_status}" != "401" ]]; then
  echo "O BFF pelo painel devolveu ${session_status} em /auth/session sem sessão, e não 401." >&2
  exit 1
fi
echo "bff: ${panel_url}/auth/session sem sessão respondeu 401"

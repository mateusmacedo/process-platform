#!/usr/bin/env bash
# Espera o painel responder pela origem do navegador, em toda requisição, e com a
# versão pedida quando há uma. Quem usa: a aplicação do env, antes de registrar a
# versão no ar, e o smoke.
# Uso: PANEL_URL=<origem> [PANEL_VERSION=<tag>] wait-for-panel.sh
set -euo pipefail

readonly panel_url="${PANEL_URL:?informe a origem do painel}"
readonly version="${PANEL_VERSION:-}"
readonly deadline_seconds="${PANEL_TIMEOUT_SECONDS:-300}"
readonly required_streak=20

last_answer="sem resposta"

# WHY: o certificado do listener é o autoassinado de localhost do L1; aqui se
# confere o caminho, e não a cadeia de confiança.
# NOTE: a tela diz a versão que a montou em data-dpl-id; o next dev não a tem.
sign_in_page_is_right() {
  local page
  page="$(curl -ksS --max-time 60 -w '\n%{http_code}' "${panel_url}/entrar" || true)"
  last_answer="${page##*$'\n'}"
  [[ "${last_answer}" == "200" ]] || return 1
  if [[ -n "${version}" && "${page}" != *"data-dpl-id=\"${version}\""* ]]; then
    last_answer="200 de outra versão"
    return 1
  fi
}

# WHY: o balanceador alterna entre os alvos do grupo, então uma resposta certa não
# prova a troca: com um alvo errado no grupo, metade dos pedidos falha.
panel_answers_every_time() {
  local attempt
  for ((attempt = 1; attempt <= required_streak; attempt++)); do
    sign_in_page_is_right || return 1
  done
}

started="$(date +%s)"
until panel_answers_every_time; do
  if (($(date +%s) - started > deadline_seconds)); then
    echo "O painel não respondeu certo em ${required_streak} pedidos seguidos a ${panel_url}/entrar em ${deadline_seconds} s${version:+ com a versão ${version}}; a última resposta foi ${last_answer}." >&2
    exit 1
  fi
  sleep 5
done
echo "ok: ${required_streak} respostas seguidas em ${panel_url}/entrar${version:+, todas da versão ${version}}, em $(($(date +%s) - started)) s"

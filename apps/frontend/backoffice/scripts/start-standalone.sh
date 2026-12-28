#!/usr/bin/env bash
# Sobe o painel compilado com o mesmo servidor da imagem de produção (a saída
# standalone do build). É do CI, para o e2e: na máquina o painel sobe no Floci
# (ADR 0050).
# NOTE: o build deixa os estáticos e o `public` fora da saída standalone, para
# quem os serve por uma borda; aqui, como na imagem, o servidor os entrega.
set -euo pipefail

if [[ -z "${CI:-}" ]]; then
  echo 'este servidor é do CI; na máquina, suba o painel no Floci: pnpm nx dev backoffice' >&2
  exit 1
fi

cd "$(dirname "${BASH_SOURCE[0]}")/.."
readonly server_dir=".next/standalone/apps/frontend/backoffice"

cp -R .next/static "${server_dir}/.next/"
cp -R public "${server_dir}/"

HOSTNAME=0.0.0.0 exec node "${server_dir}/server.js"

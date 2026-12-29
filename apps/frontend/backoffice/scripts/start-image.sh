#!/usr/bin/env bash
# Sobe a imagem de produção do painel para o e2e do CI, na porta 3000 do runner.
# Na máquina o painel sobe no Floci (ADR 0050).
set -euo pipefail

if [[ -z "${CI:-}" ]]; then
  echo 'este servidor é do CI; na máquina, suba o painel no Floci: pnpm nx dev backoffice' >&2
  exit 1
fi

image="$(bash tools/container/image.sh ref backoffice)"
exec docker run --rm --publish 3000:3000 "${image}"

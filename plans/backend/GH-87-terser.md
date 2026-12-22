# GH-87. O terser vulnerável fora do lock

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#87](https://github.com/mateusmacedo/process-platform/issues/87) (milestone `Security and Quality`) | Relatório: [GH-87-relatorio-de-decisoes.md](./GH-87-relatorio-de-decisoes.md)

## Objetivo

Fechar o alerta #35 do Dependabot, tirando a `terser@5.51.2` do `pnpm-lock.yaml`.

## Estado atual (com evidência)

- A `terser@5.51.2` chega pelo `vite@8.3.8` e pelo `minimizer-webpack-plugin@5.14.0`, que pede `^5.51.0`; a 5.51.3 e a 5.51.4 existem (`pnpm view terser versions`).
- Nenhum `package.json` precisa mudar: a faixa já aceita a corrigida.

## Escopo

- `pnpm update terser --recursive --depth Infinity`, a forma que funcionou na GH-85, não moveu o `terser` (três tentativas). Por decisão do mantenedor, a linha `terser@5.51.2: 5.51.4` entra no bloco `overrides` do `pnpm-workspace.yaml` que a GH-86 cria.

## Validação

- Nenhuma `terser@5.51.2` no lock e a esteira do PR do lote, com o e2e.

## Como voltar atrás

Reverter o commit devolve o lock anterior.

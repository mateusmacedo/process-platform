# GH-86. As cópias vulneráveis do minimatch fora do lock

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#86](https://github.com/mateusmacedo/process-platform/issues/86) (milestone `Security and Quality`) | Relatório: [GH-86-relatorio-de-decisoes.md](./GH-86-relatorio-de-decisoes.md)

## Objetivo

Fechar os alertas #32, #34 e #38 do Dependabot, tirando do lock as cópias vulneráveis do `minimatch`.

## Estado atual (com evidência)

- A `10.2.5` saiu com a GH-82. Restam a `9.0.9` (do `@swc/cli@0.8.2`, a última versão, que pede `^9.0.3`), a `10.2.6` (do `@typescript-eslint/typescript-estree@8.72.2`) e a `11.0.8` (fixada exata pelo `nx` 24.1.1 e pelos `@nx/*`, e até pela 24.2.0-beta.6).
- Só a `10.2.6` sai por atualização dentro das faixas (`typescript-eslint ^8.58.0`).

## Escopo

- `pnpm update typescript-eslint '@typescript-eslint/*' minimatch --recursive --depth Infinity --lockfile-only`.
- O primeiro bloco `overrides` do `pnpm-workspace.yaml`, por decisão do mantenedor: `minimatch@11.0.8` e `minimatch@9.0.9` para `11.0.10`, com `WORKAROUND(GH-86)` acima.

## Validação

- `pnpm why -r minimatch` só com a `3.1.5` e a `11.0.10`, e a esteira do PR do lote, com o e2e.

## Como voltar atrás

Tirar o bloco `overrides` e rodar `pnpm install`.

# GH-85. O cross-spawn na versão corrigida

Estado: concluído, PR [#98](https://github.com/mateusmacedo/process-platform/pull/98) mesclado em 21/12/2026 (`8d76983e7`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#85](https://github.com/mateusmacedo/process-platform/issues/85) (milestone `Security and Quality`) | Relatório: [GH-85-relatorio-de-decisoes.md](./GH-85-relatorio-de-decisoes.md)

## Objetivo

Fechar os alertas #33 (crítico), #36 e #37 (altos) do Dependabot, tirando o `cross-spawn@7.0.6` do `pnpm-lock.yaml`.

## Estado atual (com evidência)

- A cópia vulnerável é a `cross-spawn@7.0.6`, do `eslint@9.39.5` e do `execa@8.0.1`; os avisos valem só no Windows.

## Escopo

- `pnpm update cross-spawn --recursive --depth Infinity`, que leva a cópia à 7.1.2.

## Validação

- A esteira local inteira (o lock afeta todos os projetos), o e2e com o painel montado na worktree e a análise local do Sonar sobre o delta.
- Depois do merge: os três alertas fechados pelo Dependabot.

## Como voltar atrás

Reverter o commit devolve o lock anterior.

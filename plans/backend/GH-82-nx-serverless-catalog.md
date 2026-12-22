# GH-82. O nx-serverless no nx do catálogo

Estado: concluído, PR [#91](https://github.com/mateusmacedo/process-platform/pull/91) mesclado em 21/12/2026 (`3a8d4461d`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#82](https://github.com/mateusmacedo/process-platform/issues/82) (milestone `Security and Quality`) | Relatório: [GH-82-relatorio-de-decisoes.md](./GH-82-relatorio-de-decisoes.md)

## Objetivo

Tirar o `nx@24.0.0` do `pnpm-lock.yaml` e, com ele, o `undici@7.29.0` e o `semver@7.8.5`, fechando os 19 alertas do Dependabot da issue.

## Estado atual (com evidência)

- `tools/serverless/package.json` declara `nx` só em `peerDependencies` (`>=24.0.0`), e o lock resolve essa faixa para a 24.0.0, com o `@nx/devkit@24.1.1` do plugin ligado a ela; o catálogo fixa `nx: 24.1.1`.
- O `nx@24.0.0` traz o `undici@7.29.0` (18 alertas), o `semver@7.8.5` (1 alerta) e o `minimatch@10.2.5` (da #86).

## Escopo

- `nx` com `catalog:` em `devDependencies` do `nx-serverless`, mantendo o peer, e o `pnpm install` que atualiza o lock.
- Conferir que nenhuma cópia vulnerável do `undici` e do `semver` sobra no lock.

## Validação

- A esteira local (`pnpm format:check`, `pnpm nx sync:check` e os afetados `lint`, `typecheck`, `test` e `build`) e a análise local do Sonar sobre o delta.
- Depois do merge: os 19 alertas fechados pelo Dependabot.

## Como voltar atrás

Reverter o commit devolve o lock anterior.

# GH-92. A organização e a formatação do código pelos formatadores do repositório

Estado: concluído, PR [#94](https://github.com/mateusmacedo/process-platform/pull/94) mesclado em 21/12/2026 (`91d4f6ffa`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#92](https://github.com/mateusmacedo/process-platform/issues/92) (milestone `Processo e ferramentas`) | Relatório: [GH-92-relatorio-de-decisoes.md](./GH-92-relatorio-de-decisoes.md)

## Objetivo

Levar à `main` a organização dos imports e a formatação que o mantenedor fez pelo editor em 21/12/2026, normalizadas pelos formatadores do repositório (decisão do mantenedor).

## Estado atual (com evidência)

- 1.931 arquivos alterados no checkout principal sobre a `3a8d4461d`: 1.757 Java, 170 TypeScript e TSX, o `infra/local/docker-compose.yml`, 2 JSON, a skill `skill-go-queue-patterns` e o `.vscode/settings.json`. O diff completo está guardado em `/tmp/claude-backups/20261221_162946/`.
- Java: além dos imports, 5.626 linhas mudaram fora deles, e 1.176 linhas novas passam de 80 colunas. O perfil do Spotless (`tools/java/eclipse-formatter.xml:9`, `lineSplit` 80) quebra nessa largura, e o `build.gradle:58` aplica o perfil em `src/**/*.java`.
- TypeScript e YAML: a ordem dos imports (os aliases `@/` antes dos pacotes, os `type` no fim) e as aspas duplas contrariam o `biome.json` (`organizeImports` ligado, aspas simples). O `pre-commit` roda o `biome check --write --staged` (`lefthook.yml`).
- A skill: o diff ignorando espaço em branco é vazio; só a tabulação dos trechos Go virou espaço.
- O fixture `activity-catalog-broken/sample.do.v1.json` perdeu um espaço no fim da linha; o Biome não lê a pasta (`biome.json`), e o teste só espera a exceção de leitura.
- A causa provável: o `.vscode/settings.json` ganhou o `source.organizeImports` do TypeScript, que disputa com o do Biome, e o formatador `redhat.java` sem o perfil do projeto.
- Depois do `spotlessApply`, 14 arquivos Java ainda trocam API depreciada, e duas trocas mudam o comportamento (`DynamoAutomations` e `DynamoPeople`). Por decisão do mantenedor, eles saem desta issue e vão para a [#93](https://github.com/mateusmacedo/process-platform/issues/93).

## Escopo

- `spotlessApply` nos projetos Java, pelo `heavy-run` e sem daemon do Gradle.
- O Biome com gravação nos arquivos TypeScript, YAML e JSON alterados.
- A tabulação de volta nos trechos Go da skill.
- O `.vscode/settings.json` e o fixture como o mantenedor os deixou.
- Um commit por projeto Nx, no tipo `style`, na branch `chore/GH-92-format-code`.

## Validação

- `spotlessCheck` (no `build` dos projetos Java), `pnpm format:check`, `pnpm nx sync:check` e os afetados `lint`, `typecheck`, `test` e `build`, um por vez.
- O e2e, se algum projeto de e2e continuar afetado depois da normalização.
- A análise local do Sonar sobre o delta.

## Como voltar atrás

Reverter os commits devolve o formato anterior; o diff original do editor está no backup.

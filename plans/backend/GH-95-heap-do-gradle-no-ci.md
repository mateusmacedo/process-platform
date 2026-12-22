# GH-95. O heap do daemon do Gradle no CI

Estado: concluído, PR [#96](https://github.com/mateusmacedo/process-platform/pull/96) mesclado em 21/12/2026 (`468c3c8ad`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#95](https://github.com/mateusmacedo/process-platform/issues/95) (milestone `Processo e ferramentas`) | Relatório: [GH-95-relatorio-de-decisoes.md](./GH-95-relatorio-de-decisoes.md)

## Objetivo

Deixar o job `Checks` do CI aguentar o lote com todos os projetos Java afetados, sem mudar o teto da máquina de desenvolvimento.

## Estado atual (com evidência)

- No PR #94, o `Checks` reprovou com `Java heap space` no daemon do Gradle, com o teto de 1,5 GiB do `gradle.properties` (`org.gradle.jvmargs=-Xmx1536m`): o `integration:quarkusGenerateTestAppModel`, o `board-core:test` e o `run-persistence:compileTestJava` (execução 50899477764).
- O CI rodou as 237 tarefas sem cache, porque a organização do Nx Cloud está desativada pelo limite do plano gratuito.
- O `gradle.properties` do `GRADLE_USER_HOME` vence o do projeto (guia do Gradle, precedência das propriedades).
- O guia `docs/guides/desempenho-e-recursos.md` (linhas 35 e 45) justifica o 1,5 GiB pela máquina de desenvolvimento, que divide a RAM com o Floci e o editor.

## Escopo

- Um passo na action `.github/actions/setup`, quando ela instala o JDK, que escreve `org.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8` no `~/.gradle/gradle.properties` do runner.
- A linha do heap do CI e a explicação no guia `desempenho-e-recursos`.

## Validação

- `bash tools/lint-actions.sh`.
- Depois do merge, o `Checks` do PR #94 verde, com o rebase sobre a `main`.

## Como voltar atrás

Reverter o commit devolve o 1,5 GiB ao CI.

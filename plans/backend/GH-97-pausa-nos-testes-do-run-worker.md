# GH-97. A espera da pausa nos testes do run-worker

Estado: concluído, PR [#94](https://github.com/mateusmacedo/process-platform/pull/94) mesclado em 21/12/2026 (`91d4f6ffa`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#97](https://github.com/mateusmacedo/process-platform/issues/97) (milestone `Security and Quality`) | Relatório: [GH-97-relatorio-de-decisoes.md](./GH-97-relatorio-de-decisoes.md)

## Objetivo

Tirar a corrida do `InterpreterWorkflowPauseTest.aRunWithTwoBranchesInProgressPausesOnlyAtTheSafePoint`, que reprovou o job `Checks` do PR #94.

## Estado atual (com evidência)

- O `pause()` é sinal (`RunWorkflow.java:70`), e o `decide` é update com validador (`RunWorkflow.java:49`); o validador lê o `paused` que o handler do sinal liga (`InterpreterWorkflow.java:562`).
- O teste manda o sinal e, em seguida, o update, esperando a recusa `run_paused`; no CI, o update chegou antes do sinal e foi aceito (`assertThrows` da linha 60). Na máquina, o teste passa.
- Dos 23 usos de `pause()` nos testes do `run-worker`, só esse manda um update que espera a recusa da pausa sem esperar nada antes: os outros esperam o resultado da pausa (`nextResult`), mandam outro sinal (a ordem entre sinais é garantida) ou ignoram a pausa de propósito (`refusesADecisionAndIgnoresThePauseBeforeTheGraphIsLoaded`).

## Escopo

- `WorkflowRig.pauseAndAwait`: pede a pausa e espera a query `view()` mostrá-la, com prazo de 10 s.
- O teste da corrida passa a usá-lo.

## Validação

- `run-worker:test` da classe e a esteira do PR #94.

## Como voltar atrás

Reverter o commit devolve o `pause()` direto.

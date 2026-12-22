# GH-77. A concorrência das leituras do CalledVersions

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#77](https://github.com/mateusmacedo/process-platform/issues/77) (milestone `Escoteiros`) | Relatório: [GH-77-relatorio-de-decisoes.md](./GH-77-relatorio-de-decisoes.md)

## Objetivo

Dar às duas leituras do `CalledVersions` o mesmo teto de concorrência do `UsedConnections`, sem perder o `andFailFast`, com um teste que confira o limite e a falha.

## Estado atual (com evidência)

- `CalledVersions.of` (linha 40) e `CalledVersions.deeper`, que o `ofAllLevels` usa (linha 64), fazem `Uni.join().all(reads).andFailFast()` sem limite: um processo com muitos subprocessos dispara todas as leituras de uma vez. Os consumidores são o `PublishVersion` e o `ValidateProcess` (`of`) e o `SimulateProcess` (`ofAllLevels`).
- O `UsedConnections` limita a mesma operação: `CONCURRENCY = 4` (linha 28) e `usingConcurrencyOf(CONCURRENCY).andFailFast()` (linha 41), com o teste `UsedConnectionsTest.readsAtMostTheConcurrencyLimitAtATime`.
- Não existe `CalledVersionsTest`, e nenhum teste do backend confere o `andFailFast`.
- No Mutiny 3.3.0 (versão do lock), o `UniJoinAll` em modo `FAIL_FAST` cancela as leituras abertas e emite a falha original quando uma falha, e não assina as leituras seguintes; com `usingConcurrencyOf` o comportamento é o mesmo (`UniJoinAll.java`, `onFailure` e `trySubscribe`).
- A origem é a decisão 07.16 do [relatório da entrega 07](./07-relatorio-de-decisoes.md), que mandou o `CalledVersions` para a lista do Escoteiro.

## Escopo

- `CalledVersions`: a constante `CONCURRENCY = 4`, com o `WHY:` acima, e `usingConcurrencyOf(CONCURRENCY)` nas duas leituras; a ordem do resultado não muda.
- `CalledVersionsTest`: o limite e a falha das duas leituras (`of` e `ofAllLevels`), com 50 chamadas, 4 leituras abertas e a primeira falhando.
- Fora do escopo: o `UsedConnectionsTest` (não tem teste de falha; vai ao Escoteiro, não à entrega) e qualquer mudança nos consumidores.

## Validação

- `spotlessApply` do `process-core` e, no mesmo comando do Gradle, `:process-core:test` das classes `CalledVersionsTest`, `SimulateProcessTest` (o `ofAllLevels`) e `AnalysisTest` (o `of`, na validação com subprocesso).
- A esteira inteira (lint, typecheck, test, build, e2e e Sonar) é de quem orquestra.

## Como voltar atrás

Reverter o commit do `process-core` devolve as leituras sem limite; nada de dado nem de contrato muda.

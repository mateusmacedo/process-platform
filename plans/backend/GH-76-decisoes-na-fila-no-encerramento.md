# GH-76. As decisões que ficam na fila quando a execução encerra

Estado: concluído, PR [#99](https://github.com/mateusmacedo/process-platform/pull/99) mesclado em 22/12/2026 (`2dcc6565e`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#76](https://github.com/mateusmacedo/process-platform/issues/76) (milestone `Escoteiros`) | Relatório: [GH-76-relatorio-de-decisoes.md](./GH-76-relatorio-de-decisoes.md)

## Objetivo

Responder com `run.decision-rejected.v1` e o motivo `run_closed` a decisão que o `validateDecide` aceitou e que ficou na fila quando outro passo encerrou a execução, sem quebrar o replay das execuções abertas.

## Estado atual (com evidência)

- O laço do `run` sai quando a execução deixa de rodar e só então limpa a fila: `rejectPendingSignals` e `rejectPendingResolutions` (`InterpreterWorkflow.java:400-401`). Nada trata os `Decided` que sobram, e `handle` (`InterpreterWorkflow.java:944`) é o único que os consome.
- A decisão que chega depois do encerramento já é recusada com `run_closed` no validador (`InterpreterWorkflow.java:429-431`); a que foi validada antes e ficou na fila segue sem resposta, e o `run.closed.v1` fecha as tarefas, mas não responde à decisão.
- A cadeia de recusa existe: `RunActivityCalls.rejectDecision` (`RunActivityCalls.java:85`), `EngineActivities.rejectDecision` (`EngineActivities.java:156`), o caso de uso `RejectDecision` e `ProcessRun.rejectDecision` (`ProcessRun.java:521`), que não confere se a execução está fechada. O contrato já prevê o motivo (`packages/contracts/examples/run.decision-rejected.v1/valid/run-closed.json`).
- O `task` fecha as tarefas não finais da execução pelo `run.closed.v1` (`CloseRunTasks`, `apps/backend/task/consumer/README.md:15`) e só aplica a recusa em tarefa ainda decidida (`ApplyDecisionRejection`, `HumanTask.rejectDecision`); a linha do tempo do painel mostra a entrada `run.decision-rejected.v1` como "O processo recusou a decisão" (`timeline-text.ts:96`).
- Nenhum histórico gravado tem a atividade `RejectDecision` (`src/test/resources/histories`), e nenhum teste reproduz a corrida: o `aDecisionThatArrivesAfterAnotherResolvedTheStepIsRejected` cobre só `step_already_resolved`.
- A convenção para mudar os comandos do workflow é o marcador `Workflow.getVersion` e um histórico gravado no teste de replay ([ADR 0043](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md), "Estado e política no interpretador"); o padrão do arquivo é o do `COMPENSATION`.

## Escopo

- `InterpreterWorkflow`: `rejectPendingDecisions()`, no laço do `run`, atrás do marcador `decision-rejections`, consultado só quando há decisão na fila.
- Teste do workflow que encerra a execução com uma decisão na fila (`aDecisionOnItsWayWhenTheRunEndsIsRejectedAsClosed`).
- O replay: o histórico do mesmo cenário gravado antes da correção (`decision-left-queued.json`) e o gravado com ela (`decision-rejections.json`), no `RecordedHistoriesReplayTest`.
- O Javadoc da classe e o README do worker (a lista dos históricos e o comando de gravação).

Fora do escopo: o encerramento por cancelamento (o ramo `catch TemporalFailure`), que vai ao mantenedor (relatório de decisões, "Pendentes do mantenedor"). Não há tela nova: a resposta passa a aparecer na linha do tempo da execução, que já existe; o estado da tarefa não muda por esta recusa, porque o `run.closed.v1` e a retirada da etapa já a deixam final.

## Validação

- `spotlessApply` do `run-worker` e os testes das classes `InterpreterWorkflowTest` e `RecordedHistoriesReplayTest`, uma vez, no fim.
- O teste novo falha antes da correção (o `nextRejection` estoura o prazo) e passa depois.
- O replay do histórico gravado antes da correção, com o código novo, passa.

## Resultado da validação

- Antes da correção, o teste novo reprovou no `nextRejection` ("o workflow não chamou a atividade a tempo"), e o histórico saiu sem a atividade `RejectDecision` e sem marcador (`decision-left-queued.json`, 44 eventos).
- Com a correção, o teste passou, e o histórico saiu com a atividade `RejectDecision` e o marcador `Version` (`decision-rejections.json`, 51 eventos).
- `:run-worker:test` das classes `InterpreterWorkflowTest` (47 testes) e `RecordedHistoriesReplayTest` (2 testes, que refazem os 16 históricos, os dois novos inclusive): 0 falhas.

## Como voltar atrás

Reverter o commit do `run-worker` devolve o laço sem a recusa; as execuções que já gravaram o marcador `decision-rejections` no histórico deixam de reproduzi-lo, então a volta só vale antes de a mudança ir para um worker com execuções abertas. Depois disso, o caminho é manter o marcador e desligar o efeito, e não removê-lo.

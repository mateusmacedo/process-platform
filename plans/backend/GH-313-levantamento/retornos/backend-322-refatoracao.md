# backend: refatoração do aviso de `access` sem resposta (#322)

Nada foi compilado, formatado nem testado. Conferência só por leitura e busca. Sem commit.

## Decisões para quem orquestra

| Questão                                     | Opções                                                                                                    | Escolhida e porquê                                                                                                                                                                                                                                                                                                                  | Fonte                                                           |
| ------------------------------------------- | --------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------- |
| Há um quarto consumidor do modo sem ouvinte | a) `AdmitWaitingOccurrences` também recebe a porta; b) manter `OccurrenceOutcome.unanswered` e o `untold` | **a**. Com b o `WorkspaceRound` seguiria com dois modos, contra o pedido. Muda o momento da linha `effect=card` no stream: sai na hora da falha, antes da "Waiting occurrence handled", e não mais no `OccurrenceLines.handled`. Mensagem, medida e contagem iguais; se a admissão falhar depois, a linha já saiu (antes se perdia) | `AdmitWaitingOccurrences.java`, `OutboxFacts.java` (`admitted`) |
| Onde a porta entra                          | Parâmetro do construtor; componente de `OccurrencePorts`                                                  | Construtor: o `CreateCardForEventStart` usa `OccurrencePorts` e não avisa                                                                                                                                                                                                                                                           | `OccurrencePorts.java`                                          |
| Assinatura                                  | `(WorkspaceId, Throwable)`; receber `WorkspaceStatusUnanswered`                                           | A primeira: a porta é de `domain`, e a exceção é de `application.service`                                                                                                                                                                                                                                                           | rule `services-java`                                            |
| Como `UseCases` monta a porta               | Fábrica `WorkspaceRefusals.noticesOf(efeito)` nos produtores; bean injetado                               | Fábrica: cada caso de uso tem o próprio efeito, e as assinaturas dos produtores não mudam                                                                                                                                                                                                                                           | `consumer/config/UseCases.java`                                 |

## A porta

`core/domain/port/out/WorkspaceStatusNotices` (novo): `void unanswered(WorkspaceId workspace, Throwable cause)`. Obrigatória (`requireNonNull`) em `RunScheduledAutomations`, `ReconcileCapacityWaits`, `ReconcileWaitingOccurrences` e `AdmitWaitingOccurrences`. A borda é `WorkspaceRefusals.noticesOf(efeito)`: `schedule`, `capacity` e `card` (os dois de ocorrência). O log e a medida são os mesmos.

## O que saiu

- `WorkspaceRound`: ouvinte nulo, `tell`, `untold` e a lista `unanswered`.
- `warnUnansweredAt` e o campo `volatile` dos três casos de uso.
- `ReconcileCapacityWaits.Report.unanswered` e `ScheduleRun.unanswered`: sem leitor depois da porta (os leitores eram `ReconcilerHandler` e `ScheduleSweepHandler`).
- `OccurrenceOutcome.unanswered`: o leitor era `OccurrenceLines`, que deixou de avisar.
- `MarkUnreadable`: o acessor `unanswered()` virou `tell(porta)`.
- `ScheduleRun` com falta de resposta continua `FAILED` sem detalhe, para o handler não logar a falha de novo.

`InboxCommands.cardUnanswered` não mudou: trata a exceção que falha o comando, e não a rodada.

## Arquivos

- `core/src/main`: `WorkspaceStatusNotices` (novo), `WorkspaceRound`, `RunScheduledAutomations`, `ReconcileCapacityWaits`, `ReconcileWaitingOccurrences`, `AdmitWaitingOccurrences`, `OccurrenceAdmission`, `OccurrenceOutcome`, `MarkUnreadable`.
- `consumer/src/main`: `WorkspaceRefusals`, `UseCases`, `ReconcilerHandler`, `ScheduleSweepHandler`, `OccurrenceLines`.

## Testes adaptados

Só o construtor ganhou o aviso vazio `(workspace, cause) -> {}` (nenhuma afirmação mudou):

- `core`: `ReconcileCapacityWaitsTest` (2 pontos), `WriteDisputeSubjectsTest`, `CapacityWaitsDeletedWorkspaceTest`, `RunScheduledAutomationsTest`, `RunScheduledAutomationsDeletedWorkspaceTest`, `ReconcileWaitingOccurrencesTest`, `AdmitWaitingOccurrencesTest`, `AdmitWaitingOccurrencesDeletedWorkspaceTest`.
- `consumer`: `FlociScheduleTest`, `FlociWaitingOccurrencesTest`.

Com mudança além do aviso vazio:

| Teste                        | O que mudou                                                                                                                                                                                                                                                                          |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `DeletedWorkspaceReportTest` | Passa `WorkspaceRefusals.noticesOf(...)` nos 4 pontos; javadoc atualizado. Afirmações iguais                                                                                                                                                                                         |
| `ReconcilerHandlerTest`      | Saíram a lista do `Report` e as 2 afirmações de `WorkspaceStatusUnavailable`/`capacity` (tamanho 1 e efeito). Estão, iguais, em `DeletedWorkspaceReportTest.theReconcilerLogsAndMeasuresTheUnansweredStatus`. Nome: `...OfADeletedOrUnknownWorkspace` virou `...OfADeletedWorkspace` |
| `ScheduleSweepHandlerTest`   | Saíram o `unanswered` dos `ScheduleRun` e a afirmação do efeito `schedule` em `WorkspaceStatusUnavailable`. Está em `DeletedWorkspaceReportTest.theSweepLogsAndMeasuresTheUnansweredStatus`. O `ScheduleRun` `FAILED` ficou. Nome ajustado do mesmo modo                             |

## Depende de outro papel

- **qa (perda de cobertura):** o efeito de cada caso de uso é escolhido agora em `UseCases`, e os testes de relatório montam a porta por conta própria. Um `UseCases` ligado com o efeito errado passa verde. Falta, em `DeletedWorkspaceWiringTest`, o caso com o `access` sem resposta afirmando o efeito de cada produtor: `runScheduledAutomations` (`schedule`), `reconcileCapacityWaits` (`capacity`), `reconcileWaitingOccurrences` e `admitWaitingOccurrences` (`card`). Também não há teste do aviso da marca ilegível pelo caminho do `AdmitWaitingOccurrences` que confira a chamada à porta.
- **Quem orquestra:** `spotlessApply` e testes de `board-core`, `board-consumer` e `board`.

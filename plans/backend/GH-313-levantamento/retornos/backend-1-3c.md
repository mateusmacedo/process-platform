# GH-313: retorno do backend, passo 1.3 (complemento)

**Nada foi compilado nem rodado** (o Gradle é de quem orquestra). Conferência só por leitura, por busca das chamadas e `git diff --check` sem apontamento.

## Arquivos alterados

Todos em `apps/backend`, salvo o último.

| Arquivo                                                                                                                                                   | Mudança                                                                                                                                                    |
| --------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `integration/consumer/.../queue/InboxHandler.java`                                                                                                        | `origin=access` e `aggregateVersion` inteiro >= 1; saíram os dois construtores sem `ShutDownWorkspace`; `requireNonNull(shutDown)`; texto do log da recusa |
| `board/consumer/.../queue/InboxMessage.java`                                                                                                              | `of` devolve vazio para `workspace.deleted.v1` fora do contrato                                                                                            |
| `board/consumer/.../queue/InboxCommands.java`                                                                                                             | saíram os três construtores curtos; linha `Workspace shutdown progressed`                                                                                  |
| `board/core/.../ShutDownBoardWorkspace.java`                                                                                                              | `Progress` e `execute(closure, progress)`; linha acima de 80 colunas quebrada                                                                              |
| `run/worker/.../queue/InboxMessage.java`                                                                                                                  | campos `origin` e `aggregateVersion`                                                                                                                       |
| `run/worker/.../queue/WorkspaceDeletedRoute.java`                                                                                                         | confere os dois antes de tudo; saiu o construtor de 2 argumentos e o `if (closures == null)`                                                               |
| `board/core`: `AdmitCapacityWaits`, `ReconcileCapacityWaits`, `RunAutomations`, `RunScheduledAutomations`, `CreateCardFromIntegration`, `OccurrencePorts` | saiu o construtor curto                                                                                                                                    |
| `integration/core`: `AcceptInboundMessage`, `AttemptDelivery`                                                                                             | idem                                                                                                                                                       |
| `run/core`: `RecordRunStart`, `RecordChildRun`, `ActivateStartSubscriptions`, `MigrationConductor`                                                        | idem                                                                                                                                                       |
| `DeletedWorkspaces` dos três `core`                                                                                                                       | saíram `none()` e `NoClosures`                                                                                                                             |
| `board/consumer/.../rest/AccessWorkspaceStatus.java`                                                                                                      | B2: comentário removido                                                                                                                                    |
| `board/core/.../ReconcileCapacityWaits.java`                                                                                                              | B4: javadoc voltou para `QueueOf`                                                                                                                          |
| `integration/src/main/.../InboundEventsResource.java`                                                                                                     | B5: descrição do 503                                                                                                                                       |
| `packages/integration-persistence/.../DynamoInboundIntegrations.java`                                                                                     | B3: comentário corrigido                                                                                                                                   |

## Decisões

| Questão                                                | Opções                                             | Escolhida                                               | Por quê                                                                                                                                                                                                                                                          |
| ------------------------------------------------------ | -------------------------------------------------- | ------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Onde conferir no `board`                               | campo novo no record; em `InboxMessage.of`         | em `of`                                                 | o construtor canônico é usado por `InboxCommandsAutomationTest.java:123`; campo novo quebraria a compilação do teste. Cai no caminho malformado que já existe (`CommandsHandler.java:99-103`)                                                                    |
| Onde conferir no `run-worker`                          | em `parse`; campos no record e conferência na rota | campos e rota                                           | `DeletedWorkspaceMessagesTest.java:23-24` lê um `workspace.deleted.v1` com `origin=board` (envelope de `InboxSamples.java:53`) e quebraria no `parse`; o pedido aponta que a mensagem não leva os campos                                                         |
| Construtor curto do record do `run-worker`             | manter o de 5 argumentos; remover                  | manter, com `origin=""` e versão 0                      | não desliga proteção: o padrão é recusado pela rota. O de 6 argumentos saiu (nenhum teste o usa)                                                                                                                                                                 |
| `requireNonNull(shutDown)` no `InboxCommands`          | pôr; não pôr                                       | não pôr                                                 | 11 arquivos de teste do `board-consumer` passam `null` no 8º argumento (lista abaixo). Sem desligamento, a exclusão falha com NPE e a mensagem volta à fila: não há efeito nem confirmação. Para exigir, o qa precisa antes passar um desligamento nesses testes |
| Texto do log no `board` para exclusão fora do contrato | texto próprio; o do caminho malformado             | o que já existe (`Inbox message without the bus event`) | o pedido manda usar o caminho de cada consumidor. Ressalva: o texto não diz que o motivo foi `origin` ou versão                                                                                                                                                  |
| Contagem do andamento no `board`                       | ao fim; a cada automação gravada                   | a cada gravação                                         | é o que foi mesmo desligado, como no `integration`                                                                                                                                                                                                               |

## Testes a adaptar (qa)

Nenhum deixa de compilar: nenhum `new` em `src/test` usava os construtores removidos (conferido por contagem de argumentos).

Falham na execução por causa da conferência no `run-worker`:

| Arquivo                                                         | Linha             | Chamada nova                                                                                                                                                                                                                                 |
| --------------------------------------------------------------- | ----------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `run/worker/src/test/.../queue/WorkspaceDeletedRouteTest.java`  | 84-87 (`deleted`) | acrescentar `.put("origin", "access")` ao envelope. Atinge as chamadas das linhas 115, 129, 147, 161, 238 e 255; a 171 continuaria verde pelo motivo errado                                                                                  |
| `run/worker/src/test/.../queue/FlociWorkspaceDeletionTest.java` | 75-78             | `new InboxMessage(eventId, "workspace.deleted.v1", workspaceId, body, context, Optional.of(<instante>), "access", 2L)`. Hoje usa o de 5 argumentos, sem `occurredAt`: a rota já o recusaria pela falta do instante desde antes desta mudança |

`null` como `ShutDownBoardWorkspace` (só importa se o `requireNonNull` for exigido), todos em `board/consumer/src/test`: `FlociProcessEndAutomationTest:68`, `InboxCommandsAutomationTest:42`, `InboxCommandsTest:50`, `InboxCommandsCardStartTest:51`, `CardStartObservabilityTest:104`, `InboxCommandsRefusalTest:35`, `InboxCommandsSwapTest:43`, `FlociCommandsTest:155`, `CommandsHandlerObservabilityTest:167`, `InboxCommandsCreateCardTest:39`, `FlociCapacityTest:164`.

## Fora do meu escopo

- `apps/backend/integration/openapi/openapi.yaml:624` ainda tem a descrição antiga do 503. O arquivo é gerado pelo build do Quarkus (`application.properties:134`, `store-schema-directory=openapi`): a rodada do Gradle o regrava; conferir o diff.

## Sabotagens (previsão por leitura)

| Arquivo:linha                                    | Troca                                                | Teste que deve falhar                                                                                                                                   |
| ------------------------------------------------ | ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `integration/consumer/.../InboxHandler.java:180` | `"access".equals(...)` vira `true`                   | `InboxHandlerTest.refusesEveryInvalidDeletion...` com `other-origin.json`                                                                               |
| `InboxHandler.java:181`                          | `>= 1` vira `>= 0`                                   | o mesmo, `version-zero.json`                                                                                                                            |
| `board/consumer/.../InboxMessage.java:73`        | `"access".equals(...)` vira `true`                   | `InboxCommandsWorkspaceDeletedTest`, `other-origin.json`                                                                                                |
| `InboxMessage.java:74` (board)                   | `>= 1` vira `>= 0`                                   | o mesmo, `version-zero.json`                                                                                                                            |
| `run/worker/.../WorkspaceDeletedRoute.java:71`   | tirar a parte do `origin`; à parte, `< 1` vira `< 0` | `WorkspaceDeletedRouteTest`, `other-origin.json`; `version-zero.json`                                                                                   |
| `board/consumer/.../InboxCommands.java:135`      | `onTermination()` vira `onItem()`                    | `logsTheProgressOfTheDeletionThatFailed`                                                                                                                |
| `board/core/.../ShutDownBoardWorkspace.java:97`  | tirar o `invoke` da contagem                         | `ShutDownBoardWorkspaceTest` e `InboxCommandsWorkspaceDeletedTest.logsWhatTheDeletionShutDown` não bastam se esperarem 0; o primeiro confere o `Report` |

## O que não foi testado

- Compilação e testes: nada. Rodar `spotlessApply` e depois `:integration-core:test`, `:integration-persistence:test`, `:integration:test`, `:integration-consumer:test`, `:board-core:test`, `:board-consumer:test`, `:board:test`, `:run-core:test`, `:run-worker:test` e `:run:test`.
- Nenhum teste confere as contagens da linha de andamento do `board` (`qa-1-3.md`, "O que não foi testado").
- `flociTest`.

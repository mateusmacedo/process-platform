# Retorno do qa: passo 1-3b (GH-322)

Nada foi compilado nem testado por mim: o Gradle é de quem orquestra. Não toquei em `src/main`, nos arquivos do `qa-334` nem nos `FlociProfile`.

## Arquivos alterados

Caminhos relativos a `apps/backend`, salvo indicação.

| Projeto                 | Arquivo                                                                                                                              | O que mudou                                                                    |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------ |
| integration-core        | `testFixtures/.../InMemoryInboundIntegrations`, `InMemoryWebhooks`                                                                   | `refuseWritesWhen`: `add` e `change` recusam depois da marca                   |
| integration-core        | `ShutDownWorkspaceTest`                                                                                                              | fakes com a marca; gravação feita antes da marca                               |
| integration-core        | `CreateInboundIntegrationTest`                                                                                                       | client apagado na recusa; client órfão entregue pelo id                        |
| integration-persistence | `DynamoInboundIntegrationsTest`, `DynamoWebhookSubscriptionsTest`                                                                    | condição da marca, tradução, conflito repetido e esgotado, leitura consistente |
| integration             | `InMemoryInboundStore`, `WebhooksResourceTest`, `InboundIntegrationsResourceTest`, `CapturedLog`, `LoggedOrphanedClientsTest` (novo) | 403, log, medida, erro sem segredo                                             |
| integration-consumer    | `InboxHandlerTest`                                                                                                                   | um teste por exemplo inválido                                                  |
| board-core              | `testFixtures/.../InMemoryAutomations`, `ShutDownBoardWorkspaceTest`                                                                 | fake com a marca; `saveForShutdown`; gravação antes da marca                   |
| board-persistence       | `DynamoAutomationsTest`                                                                                                              | condição, `saveForShutdown`, tradução, recibo, conflito                        |
| board                   | `AutomationsResourceTest`, `adapters/in/rest/CapturedLog` (novo)                                                                     | 403, log e medida na criação e na alteração                                    |
| board-consumer          | `InboxCommandsWorkspaceDeletedTest`                                                                                                  | um teste por exemplo inválido                                                  |
| run-worker              | `WorkspaceDeletedRouteTest`                                                                                                          | um teste por exemplo inválido                                                  |

Backup dos arquivos não versionados, feito antes das edições: `/tmp/claude-backups/20261230_025315`.

## Vermelho esperado (item 3)

Falham hoje, por leitura do código: `other-origin.json` e `version-zero.json`, nos três consumidores. Nenhum confere `origin` nem `aggregateVersion`.

| Teste                                                                           | Falha esperada                             |
| ------------------------------------------------------------------------------- | ------------------------------------------ |
| `InboxHandlerTest.refusesEveryInvalidDeletionWithoutAnyEffect`                  | esperado `["m-1"]`, vem `[]`               |
| `InboxCommandsWorkspaceDeletedTest.refusesEveryInvalidDeletionWithoutAnyEffect` | `contains("msg-1")` falso                  |
| `WorkspaceDeletedRouteTest.refusesEveryInvalidDeletionWithoutAnyEffect`         | `assertThrows(MalformedMessage)` não lança |

`body-as-text`, `empty-workspace-id` e `missing-deleted-by` devem passar.

Depende do backend: exigir `origin == "access"` e `aggregateVersion >= 1` nos três. No `run-worker`, o `InboxMessage` não carrega esses dois campos, então `parse` ou o record precisa mudar.

Os demais testes novos cobrem código que já existe e devem passar. A prova deles são as sabotagens.

## Sabotagens

Uma por vez, desfazendo em seguida. Nenhuma foi rodada.

| #   | Arquivo e linha                                                            | Trocar                                                                                              | Deve falhar                                                                    |
| --- | -------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------ |
| S1  | `packages/integration-persistence/.../IntegrationWrites.java:63`           | remover `guarded.add(openWorkspace(...))`                                                           | `addCommits...`, `changeCommits...` (inbound e webhook)                        |
| S2  | idem `:94`                                                                 | condição por `false`                                                                                | `addOfADeletedWorkspace...`, `changeOfADeletedWorkspace...`                    |
| S3  | idem `:71`                                                                 | `atMost(CONFLICT_RETRIES)` por `atMost(1)`                                                          | `givesUpAfterThreeRepeatsOfAConflict`                                          |
| S4  | `DynamoInboundIntegrations.java:57` e `DynamoWebhookSubscriptions.java:57` | `consistentRead(false)`                                                                             | `listsTheWorkspaceWithAConsistentRead`                                         |
| S5  | `packages/board-persistence/.../CommandRecords.java:194`                   | remover `actions.add(openWorkspace(...))`                                                           | `createsOnlyWhileTheWorkspaceIsOpen`, `savesOnlyWhileTheWorkspaceIsOpen`       |
| S6  | idem `:198`                                                                | `atMost(1)`                                                                                         | `givesUpAfterThreeRepeatsOfAConflictOnTheMark`                                 |
| S7  | idem `:200`                                                                | condição por `false`                                                                                | `refusesTheCreationInADeletedWorkspace`, `refusesTheChangeInADeletedWorkspace` |
| S8  | `DynamoAutomations.java:109`                                               | `records::commit` por `records::commitWhileOpen`                                                    | `savesForTheShutdownWithoutTheMarkCondition`                                   |
| S9  | `ShutDownWorkspace.java:67-68`                                             | `return integrations.listIn(closure.workspace()).call(ignored -> closures.record(closure))`         | `shutsDownWhatWasWrittenJustBeforeTheMark`                                     |
| S10 | `ShutDownBoardWorkspace.java:51-52`                                        | `return boardsFrom(closure.workspace(), null, List.of()).call(ignored -> closures.record(closure))` | `disablesTheScheduleWrittenJustBeforeTheMark`                                  |
| S11 | idem `:94`                                                                 | `saveForShutdown` por `save`                                                                        | testes de `ShutDownBoardWorkspaceTest` que desligam agenda                     |
| S12 | `CreateInboundIntegration.java:144`                                        | `clients.delete(client.clientId())` por `Uni.createFrom().voidItem()`                               | `aWriteRefusedByTheDeletedWorkspaceDeletesTheClient`                           |
| S13 | idem `:148`                                                                | remover `orphans.left(...)`                                                                         | `aClientThatCannotBeDeletedIsHandedOverById`                                   |
| S14 | `RefusedWrites.java:37` (integration e board)                              | remover `METRICS.count(...)`                                                                        | testes `refusesTo...` das três APIs                                            |
| S15 | idem `:35-36`                                                              | remover `LOG.infof(...)`                                                                            | os mesmos                                                                      |
| S16 | `LoggedOrphanedClients.java:22`                                            | `errorf` por `warnf`                                                                                | `logsTheClientLeftBehindAsAnErrorWithItsIdOnly`                                |

## Decisões

| Questão                                      | Opções                                                   | Escolhida          | Porquê e fonte                                                                                                                                          |
| -------------------------------------------- | -------------------------------------------------------- | ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Exemplos inválidos                           | lista fixa; percorrer a pasta                            | percorrer a pasta  | exemplo novo entra sozinho; pedido `qa-1-3b.md`, item 3                                                                                                 |
| Entrada do teste nos consumidores            | montar o record; entrar pelo JSON cru                    | JSON cru           | prova a recusa em qualquer camada, do parse à rota                                                                                                      |
| Estado antes da mensagem inválida            | vazio; semeado                                           | semeado            | sem estado, "sem efeito" não prova nada                                                                                                                 |
| Fakes depois da marca                        | recusar tudo; recusar só `add`/`create`, `change`/`save` | a segunda          | espelha a persistência real; o encerramento usa `disable`, `markCredentialErased` e `saveForShutdown` (`retornos/backend-1-3b.md`)                      |
| Ordem entre disputa e marca na fake do board | marca primeiro; revisão primeiro                         | revisão primeiro   | igual a `CommandRecords.settle`                                                                                                                         |
| Gravação antes da marca                      | semear antes; gravar dentro de `record`                  | dentro de `record` | semear antes não falha se a ordem marca e listagem for invertida                                                                                        |
| Log nos testes da API do board               | conferir só a medida; copiar `CapturedLog`               | copiar             | `observability-delivery` pede o sinal com teste; a cópia duplica um auxiliar de teste, que pode ir para `testFixtures` de `tracing`, fora do meu escopo |

## InterpreterWorkflowChildrenTest

- `tmp/time/run-testes.log`: 965 testes, 2 falhas, ambas nessa classe.
- `tmp/time/run-testes2.log`: 20 testes, 1 falha, `theOpenStepWithoutChildSurvivesTheRenewalOfTheHistory` (`AssertionError`, linha 265).
- O arquivo mudou às 03:00, fora desta minha rodada de edições. Não o alterei e não conferi a versão atual.

## Não testado e resíduos

- Compilação e execução de tudo acima.
- `givesUpAfterThree...` supõe que o Mutiny devolve a última falha ao esgotar as tentativas: não conferido na biblioteca.
- `Boards.list` segue sem leitura consistente (índice secundário), sem teste.

## O que rodar

Primeiro o `spotlessApply` (os imports novos ficaram fora de ordem) e depois um teste por vez:

```bash
./gradlew --no-daemon :integration-core:spotlessApply :integration-persistence:spotlessApply :integration:spotlessApply :integration-consumer:spotlessApply :board-core:spotlessApply :board-persistence:spotlessApply :board:spotlessApply :board-consumer:spotlessApply :run-worker:spotlessApply
```

`:integration-core:test`, `:integration-persistence:test`, `:integration:test`, `:integration-consumer:test`, `:board-core:test`, `:board-persistence:test`, `:board:test`, `:board-consumer:test`, `:run-worker:test`.

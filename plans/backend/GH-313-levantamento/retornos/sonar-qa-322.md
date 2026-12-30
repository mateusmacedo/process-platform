# Sonar do PR #367: retorno do qa

Os 44 achados de Java em `src/test` e `src/testFixtures` foram corrigidos; nenhum julgado falso positivo. **Nada foi compilado nem testado**: o Gradle é de quem orquestra.

## O que rodar

- `spotlessApply` e `testClasses` em: `board-core`, `board-consumer`, `board-persistence`, `integration`, `integration-core`, `integration-consumer`, `integration-persistence`, `run-core`, `run-worker`, `run-persistence`, `machine-client` e `tracing`. Há linhas acima de 80 colunas e imports fora de ordem para o Spotless ajustar.
- `test` dos mesmos módulos.
- `FlociScheduleTest` e `FlociWaitingOccurrencesTest` só mudaram o nome de um parâmetro; têm a tag do Floci e não rodam na suíte comum (o `testClasses` compila).

Falha esperada: nenhuma. É refatoração de teste, sem passo vermelho.

## Achados

| Regra | Teste e linha                                                    | O que mudou                                                             |
| ----- | ---------------------------------------------------------------- | ----------------------------------------------------------------------- |
| S5778 | `board/consumer` `InboxCommandsRefusalTest:65`                   | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `board-persistence` `DynamoCardsTest:403`                        | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `board-persistence` `DynamoCardsTest:423`                        | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `board-persistence` `DynamoStartOccurrencesTest:428`             | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `board-persistence` `DynamoStartOccurrencesTest:448`             | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `board-persistence` `DynamoWorkspaceClosuresTest:88`             | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `machine-client` `WorkspaceStatusAnswersTest:76`                 | o `Uni` com falha sai da lambda                                         |
| S5778 | `run/worker` `DeletedWorkspaceMessagesTest:49`                   | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `run/worker` `WorkspaceDeletedRouteTest:219`                     | a lambda chama só `receive(..)`, que monta a mensagem, entrega e espera |
| S5778 | `run/worker` `WorkspaceDeletedRouteTest:241`                     | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `run/worker` `AccessWorkspaceStatusTest:84`                      | `answering(503)` sai da lambda                                          |
| S5778 | `run/worker` `DeletedWorkspaceWiringTest:108`                    | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `run-persistence` `DynamoRunsTest:361`                           | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `run-persistence` `DynamoRunsTest:381`                           | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `run-persistence` `DynamoWorkspaceClosuresTest:88`               | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration/consumer` `AccessWorkspaceStatusTest:88`            | `answering(503)` sai da lambda                                          |
| S5778 | `integration` `AccessWorkspaceStatusTest:88`                     | `answering(503)` sai da lambda                                          |
| S5778 | `integration-persistence` `DynamoInboundIntegrationsTest:278`    | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoInboundIntegrationsTest:290`    | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoInboundIntegrationsTest:316`    | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoWebhookSubscriptionsTest:247`   | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoWebhookSubscriptionsTest:259`   | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoWebhookSubscriptionsTest:285`   | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration-persistence` `DynamoWorkspaceClosuresTest:87`       | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration/core` `AcceptInboundMessageDeletedWorkspaceTest:46` | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S5778 | `integration/core` `ShutDownWorkspaceTest:153`                   | `failingAfterOneDeletion()` sai da lambda                               |
| S5778 | `run/core` `RecordRunStartTest:233`                              | o `Uni` é montado antes; a lambda só chama `await(...)`                 |
| S6213 | `board/core` `ShutDownBoardWorkspaceTest:170`                    | `record` virou `markClosed` (declaração e delegação)                    |
| S6213 | `integration/core` `ShutDownWorkspaceTest:214`                   | `record` virou `markClosed` (declaração e delegação)                    |
| S6213 | `integration` `InMemoryWorkspaceClosureStore:23`                 | `record` virou `markClosed` (declaração e delegação)                    |
| S6213 | `board/core` `InMemoryWorkspaceClosures:21`                      | `record` virou `markClosed` (declaração e delegação)                    |
| S6213 | `integration/core` `InMemoryWorkspaceClosures:25`                | `record` virou `markClosed` (declaração e delegação)                    |
| S6213 | `run/core` `InMemoryWorkspaceClosures:21`                        | `record` virou `markClosed` (declaração e delegação)                    |
| S1612 | `tracing` `CleaningSpanExporterTest:48`                          | `lines.written::toString`                                               |
| S1117 | `board/consumer` `FlociScheduleTest:249`                         | parâmetro do lambda `workspace` virou `unreadable`                      |
| S1117 | `board/consumer` `FlociWaitingOccurrencesTest:112`               | parâmetro do lambda `workspace` virou `unreadable`                      |
| S2699 | `board-persistence` `DynamoCardsTest:411`                        | verifica o resultado da criação repetida (`created`)                    |
| S2699 | `board-persistence` `DynamoStartOccurrencesTest:436`             | verifica o resultado da criação repetida (`created`)                    |
| S2699 | `run-persistence` `DynamoRunsTest:369`                           | verifica o resultado da criação repetida (`created`)                    |
| S1130 | `board/consumer` `ScheduleSweepHandlerTest:88`                   | `throws` removido                                                       |
| S1130 | `board/consumer` `OutboxFactsAutomationTest:92`                  | `throws` removido                                                       |
| S1128 | `board/consumer` `DeletedWorkspaceWiringTest:18`                 | import removido                                                         |
| S2093 | `board/consumer` `DeletedWorkspaceReportTest:251`                | try-with-resources com `CapturedLines.capture(logger, lines)`           |
| S8924 | `integration-persistence` `DynamoInboundIntegrationsTest:98`     | `verify` pelo import estático já existente                              |

## Ajustes pelas assinaturas novas do backend

- `record` -> `markClosed` em todos os usos dos testes e das três `InMemoryWorkspaceClosures`.
- `CreateInboundIntegrationTest`: `ClientProvisioning` (2 chamadas).
- `MigrationRoutesTest` (2), `MigrationBatchEndToEndTest` e `MigrationConductorTest`: `MigrationConductor.Tracking`.
- `run-worker` `DeletedWorkspaceWiringTest`: `useCases.migrationTracking(records, advancer)`, para o teste de montagem passar pelo produtor.

## Decisões

| Questão                                                                   | Opções                                                                                                          | Escolhida e porquê                                                                                                                                                                         |
| ------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| De quem é `src/testFixtures` (o pedido fala em `src/test`)                | tratar como do qa; deixar ao backend                                                                            | do qa: `pedidos/regras-comuns.md`, escopo de escrita                                                                                                                                       |
| S5778 com `.await().atMost/indefinitely` (duas chamadas)                  | guardar o `UniAwait` numa variável; helper `await(pending)`                                                     | helper `await`, forma já usada nos testes da `main` (`MockedDynamo.await` de `board-persistence` e `run-persistence`, `RunSamples.await`)                                                  |
| Onde fica o helper                                                        | um lugar por lib; privado em cada classe                                                                        | `MockedDynamo` nas persistências (`integration-persistence` ganhou o dele, igual aos vizinhos); privado na classe onde o módulo não tinha um                                               |
| Prazo nos testes de `integration-persistence` que usavam `indefinitely()` | manter sem prazo; 5 s                                                                                           | 5 s, como `MockedDynamo` de `board` e `run`; os mocks respondem na hora                                                                                                                    |
| `WorkspaceDeletedRouteTest:219`                                           | `await(route.deliver(..))`; `route.deliver(rejected)` com a mensagem fora da lambda; helper `receive(resource)` | `receive`: a recusa pode vir do `InboxMessage.parse` (caso `invalid/body-as-text.json`, `body` como texto) ou do `deliver`, e o helper mantém as duas dentro da lambda, como o teste fazia |
| S2093                                                                     | `close()` na `CapturedLines` com fábrica `capture`; recurso local no teste                                      | fábrica e `close`, o padrão do `MeasureLines`; o construtor público segue para os outros usos                                                                                              |

## Não conferido

- Compilação, formatação e todos os testes (Gradle).
- Se o Sonar aceita cada forma nova: só a análise do PR confirma. No `receive`, a lambda tem uma chamada, mas por dentro há o `parse` e a entrega, porque o teste prova a recusa em qualquer dos dois.
- O aviso `[try]` do javac para o recurso `captured` sem uso em `DeletedWorkspaceReportTest`: o `build.gradle` da raiz só liga `-parameters`, sem `-Werror`.

## Depende de outro papel

Nada. O S1135 de `SpanCleaning` está no retorno do backend.

## Arquivos alterados (53)

- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/CapturedLines.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/queue/InboxCommandsRefusalTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/DeletedWorkspaceReportTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/FlociScheduleTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/FlociWaitingOccurrencesTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFactsAutomationTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/stream/ScheduleSweepHandlerTest.java`
- `apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/config/DeletedWorkspaceWiringTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/AdmitWaitingOccurrencesDeletedWorkspaceTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/CapacityWaitsDeletedWorkspaceTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/CreateCardForEventStartDeletedWorkspaceTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/CreateCardFromIntegrationTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/DeletedWorkspacesTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/ReconcileCapacityWaitsTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/RunAutomationsDeletedWorkspaceTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/RunScheduledAutomationsDeletedWorkspaceTest.java`
- `apps/backend/board/core/src/test/java/dev/processplatform/board/core/application/service/ShutDownBoardWorkspaceTest.java`
- `apps/backend/board/core/src/testFixtures/java/dev/processplatform/board/core/application/service/InMemoryWorkspaceClosures.java`
- `apps/backend/integration/consumer/src/test/java/dev/processplatform/integration/consumer/adapters/in/queue/DeliveriesHandlerTest.java`
- `apps/backend/integration/consumer/src/test/java/dev/processplatform/integration/consumer/adapters/out/rest/AccessWorkspaceStatusTest.java`
- `apps/backend/integration/core/src/test/java/dev/processplatform/integration/core/application/service/AcceptInboundMessageDeletedWorkspaceTest.java`
- `apps/backend/integration/core/src/test/java/dev/processplatform/integration/core/application/service/AttemptDeliveryDeletedWorkspaceTest.java`
- `apps/backend/integration/core/src/test/java/dev/processplatform/integration/core/application/service/CreateInboundIntegrationTest.java`
- `apps/backend/integration/core/src/test/java/dev/processplatform/integration/core/application/service/DeletedWorkspacesTest.java`
- `apps/backend/integration/core/src/test/java/dev/processplatform/integration/core/application/service/ShutDownWorkspaceTest.java`
- `apps/backend/integration/core/src/testFixtures/java/dev/processplatform/integration/core/application/service/InMemoryWorkspaceClosures.java`
- `apps/backend/integration/src/test/java/dev/processplatform/integration/adapters/in/rest/InMemoryWorkspaceClosureStore.java`
- `apps/backend/integration/src/test/java/dev/processplatform/integration/adapters/out/rest/AccessWorkspaceStatusTest.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/ActivateStartSubscriptionsTest.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/MigrationBatchEndToEndTest.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/MigrationConductorTest.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/RecordRunStartTest.java`
- `apps/backend/run/core/src/test/java/dev/processplatform/run/core/application/service/RunChildrenTest.java`
- `apps/backend/run/core/src/testFixtures/java/dev/processplatform/run/core/application/service/InMemoryWorkspaceClosures.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/EngineActivitiesTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/BindingRoutesTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/DeletedWorkspaceMessagesTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/MigrationRoutesTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/StartRequestedRouteTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/WorkspaceDeletedRouteTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/out/rest/AccessWorkspaceStatusTest.java`
- `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/config/DeletedWorkspaceWiringTest.java`
- `packages/board-persistence/src/test/java/dev/processplatform/board/persistence/DynamoCardsTest.java`
- `packages/board-persistence/src/test/java/dev/processplatform/board/persistence/DynamoStartOccurrencesTest.java`
- `packages/board-persistence/src/test/java/dev/processplatform/board/persistence/DynamoWorkspaceClosuresTest.java`
- `packages/integration-persistence/src/test/java/dev/processplatform/integration/persistence/DynamoInboundIntegrationsTest.java`
- `packages/integration-persistence/src/test/java/dev/processplatform/integration/persistence/DynamoWebhookSubscriptionsTest.java`
- `packages/integration-persistence/src/test/java/dev/processplatform/integration/persistence/DynamoWorkspaceClosuresTest.java`
- `packages/integration-persistence/src/test/java/dev/processplatform/integration/persistence/MockedDynamo.java`
- `packages/machine-client/src/test/java/dev/processplatform/machine/client/WorkspaceStatusAnswersTest.java`
- `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoRunsTest.java`
- `packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoWorkspaceClosuresTest.java`
- `packages/tracing/src/test/java/dev/processplatform/tracing/CleaningSpanExporterTest.java`

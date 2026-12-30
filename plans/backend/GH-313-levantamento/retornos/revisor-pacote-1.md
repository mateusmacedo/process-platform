# Revisão independente do pacote 1 (#322, #334 e #366)

Feita em 30/12/2026, por leitura do código da worktree `GH-322` (último commit `b84745c46`, mais o que está sem commit). Não rodei teste, build, `javac` nem container. Os resultados de teste citados vêm dos registros que já estavam em `tmp/time/`, com o nome do arquivo. As sabotagens da última tabela são **previsões de leitura**: quem prova é a rodada.

Abreviações: `BC` = `apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service`; `IC` = o equivalente em `integration/core`; `RC` = o equivalente em `run/core`.

## Veredito

O desenho da proteção está bem aplicado: marca antes de tudo, conferência no momento do efeito e gravação condicionada. A produção liga a conferência em todos os pontos. O pacote ainda **não está pronto**: há testes vermelhos com causa conhecida, a conferência final no Floci vai parar por um erro do próprio roteiro, e a ligação de produção não tem teste que a proteja.

## Achados

### Altos

**A1. Os três consumidores aceitam um `workspace.deleted.v1` que o contrato proíbe.** Já conhecido por quem orquestra (`pedidos/backend-1-3c.md`); confirmo que segue sem correção.

- Cenário: um evento com `origin` diferente de `access`, ou com `aggregateVersion` 0, chega à fila. O serviço grava a marca, apaga as credenciais no Cognito e cancela as execuções. Nada disso se desfaz.
- Código: `board/consumer/.../queue/InboxMessage.java:60` troca versão ausente ou negativa por 0. `run/worker/.../queue/InboxMessage.java:64-85` e `integration/consumer/.../queue/InboxHandler.java` não leem os dois campos.
- Prova: `tmp/time/rodada3.log`, `other-origin.json` e `version-zero.json` vermelhos em `InboxHandlerTest`, `InboxCommandsWorkspaceDeletedTest` e `WorkspaceDeletedRouteTest`.

**A2. O roteiro da conferência final procura a marca na chave errada para o `board` e o `run`.** Nenhum retorno cita.

- Cenário: com tudo certo, `apps/backend/access/scripts/smoke-workspace-deletion.sh:375-377` espera a marca no `board` e termina com "ficou sem a marca do workspace excluído".
- Código: `table_item` (linhas 238-242) lê `pk=WS#<ws>`, `sk=CLOSED`. Só o `integration` grava assim (`packages/integration-persistence/.../DynamoWorkspaceClosures.java:60-62`). `board` e `run` gravam `pk=WS#<ws>#CLOSED` (`packages/board-persistence/.../DynamoWorkspaceClosures.java:61-63` e `packages/run-persistence/.../DynamoWorkspaceClosures.java:61-63`).

**A3. Nenhum teste percebe se a produção deixar de conferir o espaço, no `board`, no `run/worker` e no consumidor do `integration`.** A ligação de hoje está certa; o que falta é a proteção dela.

- Cenário: alguém troca, em `UseCases`, o construtor completo pelo curto, que ainda existe na produção e usa `DeletedWorkspaces.none()`. Compila, os testes ficam verdes, e o espaço excluído volta a criar cartão e execução.
- Construtores curtos: `BC/AdmitCapacityWaits.java:75-79`, `BC/ReconcileCapacityWaits.java:140-144`, `BC/RunAutomations.java:107-111`, `BC/RunScheduledAutomations.java:97`, `BC/CreateCardFromIntegration.java:63`, `BC/OccurrencePorts.java:20`, `IC/AcceptInboundMessage.java:62`, `IC/AttemptDelivery.java:68`, `RC/RecordRunStart.java:56`, `RC/RecordChildRun.java:45`, `RC/ActivateStartSubscriptions.java:122` e `RC/MigrationConductor.java:140`.
- Testes: `UseCasesTest` do `board/consumer` e do `integration/consumer` só conferem que o produtor devolve algo não nulo. O `run/worker` não tem teste do `UseCases`. Os testes de Floci listados em busca passam `NoWorkspaceDeleted.check()`.
- A API do `integration` está protegida: `InboundEventsResourceTest` passa pela aplicação inteira.
- Correção sugerida: remover os construtores curtos. O item 3 do `backend-1-3c` só cobre os do desligamento e da marca, e não estes.

**A4. A suíte do `access` está vermelha por causa da rota nova.** Nenhum retorno cita.

- `PermissionMatrixTest.coversEveryOperationOfTheOpenApi` falha com "operations of the OpenAPI without a row: [GET /workspaces/{id}/status]" (`tmp/time/prova1.log:57` e o XML do teste). Falta a rota em `MACHINE_ONLY`, `PermissionMatrixTest.java:115-116`.
- É teste a completar, e não proteção a afrouxar: a recusa da pessoa e a do escopo já têm teste em `WorkspaceStatusResourceTest`.

**A5. O `access-consumer` não sobe nos testes, e a prova de limpeza do trace dele não existe hoje.**

- `TraceCleaningWiringTest` e `OutboxWiringTest` falham na partida com `ClassNotFoundException: ...awssdk.v2_2.AwsSdkTelemetry` (`tmp/time/prova1.log:1544-1556`).
- Causa provável, não provada: `access/consumer/src/main/resources/application.properties:74-75` liga a telemetria do SDK da AWS sem o desligamento em `%test` que `board/consumer` (87-88) e `task/consumer` (79-80) têm.
- O `run/consumer` (73-74) tem a mesma falta e ganhou o mesmo teste: deve falhar igual. Não achei rodada dele.
- `qa-1-6` conta 12 provas de ligação; ao menos esta não passa.

### Médios

**M1. O teste não liga a recusa do núcleo do `board` à medida.**

- Os testes do núcleo conferem só o resultado (`CapacityWaitsDeletedWorkspaceTest`, `RunScheduledAutomationsDeletedWorkspaceTest`). Os dos handlers recebem um relatório pronto (`ReconcilerHandlerTest`, `ScheduleSweepHandlerTest`).
- Cenário: trocar `closed.found()` e `closed.unanswered()` por listas vazias em `BC/ReconcileCapacityWaits.java:315` faz o log e a medida `effect=capacity` sumirem, com tudo verde. O mesmo vale para o espaço levado no `ScheduleRun` da agenda.

**M2. Com o `access` lento, some justamente o aviso de que ele não responde.**

- O registro sai só depois da rodada inteira (`ScheduleSweepHandler.java:67-69,104-105`; `ReconcilerHandler.java:69-75,80-82`), e a rodada tem teto de 50 s.
- Cenário: 10 agendas vencidas, cada consulta levando até 1 s de conexão e 5 s de leitura, em sequência e sem reaproveitar a resposta por espaço (`BC/RunScheduledAutomations.java:113-127`). São até 60 s: o relatório é descartado, e o log diz só que a rodada parou.
- A conferência 1-2 já sugeria consultar uma vez por espaço. O reconciliador de vagas faz isso; a agenda e `BC/OccurrenceAdmission.java:96` não.

**M3. Falha ao ler a marca some em silêncio na admissão de ocorrência.**

- `BC/OccurrenceAdmission.java:127-132` troca a falha por vazio, e `:106-108` devolve "nada a fazer". Não conta em `failed`, não gera log nem medida. A ocorrência fica na fila sem ninguém saber o motivo. Não há teste do caso.

**M4. Há corrida entre a conferência e a gravação no `run` e na criação de cartão.**

- `RC/RecordRunStart.java:86-91` confere o espaço, consulta o `process` por HTTP e só então grava. `packages/run-persistence/.../CommandRecords.java:92-104` não condiciona à marca. O mesmo vale para `RecordChildRun.java:71-81`, `ActivateStartSubscriptions.java:177-190`, `MigrationConductor.java:406-411` e o cartão.
- Cenário: a marca e a listagem do cancelamento ocorrem entre a conferência e a gravação. A execução nasce depois da listagem e ninguém a cancela.
- A janela é estreita. O passo 1-3b fechou a mesma janela para integração, webhook e automação, e o ADR 0046 (linha 26) só promete essas três. Fechar ou aceitar é decisão a registrar.

**M5. Depois do consumo, o evento externo é recusado sem aparecer como espaço excluído.**

- `FindActiveInboundClient.java:36-38` devolve vazio para a integração já desligada, e `IC/AcceptInboundMessage.java:81-85` recusa antes de chegar à marca. O remetente com token ainda válido recebe o 403 comum, sem a linha "workspace deleted" nem a medida.
- A recusa em si está correta. O segundo critério da #322 fica coberto só no intervalo antes do consumo.

**M6. Falta o gráfico pedido no desenho.** `DeletedWorkspaceRefusals` e `WorkspaceStatusUnavailable` não aparecem em `infra/` nem em `docs/`. O desenho (seção 5) pede o gráfico por `effect` nos painéis `integrations` e `board`. Quem opera só vê a recusa pesquisando o log.

**M7. O `board` não registra o andamento quando o desligamento falha no meio.** `BC/ShutDownBoardWorkspace.java:55-56` só conta no fim. `logsTheProgressOfTheDeletionThatFailed` está vermelho (`rodada3.log:1399`). Já está no `backend-1-3c`.

**M8. A execução mãe com filha recusada está sem prova verde.** Em `filha.log:122`, `theMotherWhoseChildWasRefusedStaysOpenAndEndsWhenCancelled` falha na linha 255: o encerramento não chega. O registro mostra `ACTIVITY_UNKNOWN`, o que sugere disputa no servidor de teste. O `FakeActivities.java` tem data próxima à dessa rodada, e a `rodada3` não traz falha dessa classe nem prova que ela rodou. Rodar de novo a classe inteira antes de confiar.

### Baixos

- **B1.** As esperas de espaço excluído ocupam o teto de 100 colunas e 100 vencimentos do reconciliador (`BC/ReconcileCapacityWaits.java:48-49,165-166`), porque são puladas sem sair da fila. Com muitas delas, as mais antigas atrasam espaços ativos. O efeito é passageiro: quando a execução cancelada fecha, `BC/CloseCardRun.java:97,111` retira a espera. Se o `run.closed` não chegar, vira permanente. Até lá, log e medida se repetem a cada rodada. Filtrar antes de cortar em 100 resolve.
- **B2.** Comentário falso em `board/consumer/.../adapters/out/rest/AccessWorkspaceStatus.java:15-17`: diz que a falta de resposta é registrada ali; quem registra é `WorkspaceRefusals.unanswered`.
- **B3.** Comentário falso em `DynamoInboundIntegrations.java:182-185`: diz que a exclusão desliga a integração marcada para remoção. `IC/ShutDownWorkspace.java` só apaga a credencial dela.
- **B4.** Javadoc solto em `BC/ReconcileCapacityWaits.java:80` ("Uma coluna com espera na fila."), acima de `Closures`; `QueueOf` (121) ficou sem o dele.
- **B5.** `InboundEventsResource.java:115-116` descreve o 503 só como falha ao gravar; agora ele também cobre a situação sem resposta.
- **B6.** `WorkspaceDeletedRoute.java:74-76` ignora a marca quando `closures` é nulo. Já está no `backend-1-3c`.
- **B7.** `Automations.saveForShutdown` é `default` na porta (`Automations.java:53`). Um adaptador novo que não a sobrescreva será recusado pela própria marca. O atual sobrescreve (`DynamoAutomations.java:107-110`).
- **B8.** `DeletedWorkspaceMessages.java:33-36` conta de novo a cada reentrega de migração já encerrada, e `ScheduleSweepHandler.java:97-105` registra a mesma falha em duas linhas.
- **B9.** `check-workspace-deletion.mjs` aceita como prova de consumo o tipo do evento escrito em qualquer arquivo de produção: uma constante sem uso passa.
- **B10.** Formatação: linha acima de 80 colunas em `ShutDownBoardWorkspace.java:94` e imports fora de ordem em vários arquivos (exemplos: `FakeActivities.java`, `MigrationConductorTest.java`). Pedir `spotlessApply`.
- **B11.** `gradle/verification-metadata.xml` ganhou entradas do Quarkus 3.39.2, diferente da versão do projeto. Confirmar a origem antes do commit.

## Afirmações dos retornos

| Retorno         | Afirmação                                                      | Veredito                                                                    | Evidência                                                                                                                      |
| --------------- | -------------------------------------------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| backend-1-0     | A rota do `access` exige o escopo próprio e aceita só máquina  | Confirmada                                                                  | `WorkspaceStatusResource.java:50`, `MachineCaller.java:36-46`, `application.properties:57,64,66`                               |
| backend-1-0     | Espaço excluído responde o mesmo 403 de qualquer recusa        | Confirmada                                                                  | `IntegrationError.java:33`, `ErrorMapper.java:52`, `InboundEventsResourceTest.java:98-119`                                     |
| backend-1-0     | Prazo de 2 s na API do `integration` e 5 s nos consumidores    | Confirmada                                                                  | `integration/.../application.properties:154-155`; consumidores do `board` 94-95, do `integration` 99-100; `run/worker` 110-111 |
| backend-1-2     | Só o 404 com `not_found` conta como excluído                   | Confirmada                                                                  | `WorkspaceStatusAnswers.java:31-46` e o teste da lib                                                                           |
| backend-1-2     | A produção passa a conferência em todos os casos de uso        | Confirmada, sem teste que a proteja (A3)                                    | `UseCases` dos quatro módulos                                                                                                  |
| backend-1-2     | A situação é perguntada uma vez por espaço em cada rodada      | Exagerada: só no reconciliador de vagas                                     | `ReconcileCapacityWaits.java:97-109` contra `RunScheduledAutomations.java:121-127`                                             |
| backend-1-2     | O adaptador do `board` não registra mais a falta de resposta   | Confirmada; o comentário ficou falso (B2)                                   | `AccessWorkspaceStatus.java:15-17`                                                                                             |
| backend-1-2     | A migração de espaço excluído termina em `FAILED`              | Confirmada                                                                  | `MigrationConductor.java:454-468`, `MigrationRecord.java:148-168`                                                              |
| backend-1-2     | A mãe com filha recusada fica aberta e termina no cancelamento | Código confere; teste sem verde conhecido (M8)                              | `InterpreterWorkflow.java:2865-2872`, `EngineActivities.java:191-208`                                                          |
| backend-1-2     | O client só conta como apagado depois de confirmar o pool      | Confirmada                                                                  | `CognitoClientRemoval.java:41-61`                                                                                              |
| backend-1-3b    | A gravação é recusada na mesma transação da marca              | Confirmada                                                                  | `IntegrationWrites.java:62-65`, `CommandRecords.java:190-194`                                                                  |
| backend-1-3b    | O conflito é repetido até três vezes                           | Confirmada                                                                  | `IntegrationWrites.java:71`, `CommandRecords.java:198`                                                                         |
| backend-1-3b    | O client órfão sai em erro, só com o id                        | Confirmada                                                                  | `LoggedOrphanedClients.java:22-24`                                                                                             |
| backend-1-3b    | As permissões de `ConditionCheckItem` já existiam nas APIs     | Confirmada                                                                  | `integration/serverless.yml:89`, `board/serverless.yml:91`                                                                     |
| backend-1-3b    | O ADR 0046 não foi editado                                     | Desatualizada: hoje está editado                                            | ADR 0046, linhas 20-31                                                                                                         |
| backend-1-6     | A limpeza ocorre na origem, em Java e em Go, com lista única   | Confirmada                                                                  | `CleaningSpanExporter.java`, `packages/go-tracing`, `span-attributes.json`                                                     |
| backend-1-6     | A falha descarta só aquele span, com aviso por lote            | Confirmada para exceção; `Error` não é capturado em Java                    | `CleaningSpanExporter.java`                                                                                                    |
| qa-1-6          | Doze testes provam a ligação da limpeza                        | Exagerada: o do `access-consumer` não sobe (A5)                             | `prova1.log:1544`                                                                                                              |
| qa-1-3, qa-1-3b | O evento inválido não tem efeito                               | Falsa no código de hoje; os vermelhos são esperados e foram declarados (A1) | `rodada3.log`                                                                                                                  |
| devops-1-4      | A permissão no Cognito fica só no ARN do pool                  | Confirmada                                                                  | `integration/consumer/serverless.yml:72-76`                                                                                    |
| devops-1-4      | O roteiro estendido confere a marca nos três serviços          | Falsa para `board` e `run` (A2); declarou que não rodou                     | `smoke-workspace-deletion.sh:238-246,375-377`                                                                                  |
| devops-1-6      | O coletor lê a mesma lista por marcador                        | Confirmada na leitura; a imagem real fica sem como conferir lendo           | módulo `observability-stack`                                                                                                   |
| todos           | Nenhum teste apagado ou ignorado                               | Confirmada                                                                  | diff contra `origin/main`                                                                                                      |

As trocas de `written.size()` nos testes de persistência **não** são afrouxamento: o número subiu um, e cada teste ganhou `assertOpenWorkspaceGuard`.

**Sem como conferir lendo:** se `oidc-client.connection-timeout=3s` limita também a resposta do token; o comportamento do Floci para client ausente; tudo o que os retornos validaram por `javac` fora do Gradle.

## Critérios de aceite

| Issue | Critério                                                                           | Situação                                                                                                                                                   |
| ----- | ---------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #322  | Evento recusado, agenda sem disparo, webhook sem envio, reproduzido antes e depois | Código e teste unitário existem. Falta a prova no Floci, travada por A2                                                                                    |
| #322  | Recusa em log e medida                                                             | Parcial: M1 e M5                                                                                                                                           |
| #322  | Serviço novo sem consumo reprova na esteira                                        | Atendido, com o limite de B9; roda no `ci.yml`                                                                                                             |
| #322  | Tela, API e BFF juntas                                                             | Não se aplica: a rota nova é só entre serviços                                                                                                             |
| #322  | O que faz, recusa e falha aparece, com teste                                       | Parcial: M1, M2, M3, M6 e M7                                                                                                                               |
| #322  | Documentação, contrato e ADR                                                       | ADRs 0033, 0040 e 0046 atualizados. O código ainda não cumpre o contrato (A1); as medidas novas não estão nos guias (M6)                                   |
| #334  | Span sem query, identificador, cookie, token nem corpo, com teste nos serviços     | Parcial: falta o `access-consumer` e, provavelmente, o `run-consumer` (A5)                                                                                 |
| #334  | Lista num lugar só, e divergência reprova                                          | Atendido                                                                                                                                                   |
| #334  | Tela, API e BFF juntas                                                             | Não se aplica                                                                                                                                              |
| #334  | Log, medida ou trace, com teste                                                    | Código presente. `saysAtTheStartThatTheCleaningIsOn` falhou em `tracing2.log:34`; a `rodada3` não mostra falha dele, mas confirmar                         |
| #334  | Documentação, contrato e ADR                                                       | Atendido: ADR 0052, guia e `AGENTS.md`                                                                                                                     |
| #366  | Os cinco critérios                                                                 | Atendidos, com teste em `issue-progress.spec.mjs` e `session-note.spec.mjs`. Observação: issue de worktree com `Done` e ainda aberta volta a `In Progress` |

## Sabotagens

As de S1 a S16 vieram do `qa-1-3b`. Todas as linhas existem.

| Id     | Arquivo e linha                                                                  | Troca                                          | Teste que deve falhar                                                                                  |
| ------ | -------------------------------------------------------------------------------- | ---------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| S1     | `IntegrationWrites.java:63`                                                      | Tirar o `guarded.add`                          | Os que chamam `assertOpenWorkspaceGuard`                                                               |
| S2     | `IntegrationWrites.java:94`                                                      | Condição sempre falsa                          | `addOfADeletedWorkspaceIsRefused...`, `changeOf...`                                                    |
| S3     | `IntegrationWrites.java:71`                                                      | `atMost(1)`                                    | `givesUpAfterThreeRepeatsOfAConflict`                                                                  |
| S4     | `DynamoInboundIntegrations.java:57` e `DynamoWebhookSubscriptions.java:57`       | `consistentRead(false)`                        | `listsTheWorkspaceWithAConsistentRead`. O `sabotar.py` só troca o primeiro                             |
| S5     | `CommandRecords.java:194` (board)                                                | Tirar a condição                               | `createsOnly...`, `savesOnlyWhileTheWorkspaceIsOpen`                                                   |
| S6     | `CommandRecords.java:198`                                                        | `atMost(1)`                                    | `givesUpAfterThreeRepeatsOfAConflictOnTheMark`                                                         |
| S7     | `CommandRecords.java:200`                                                        | Condição sempre falsa                          | `refusesTheCreation...`, `refusesTheChangeInADeletedWorkspace`                                         |
| S8     | `DynamoAutomations.java:109`                                                     | `commitWhileOpen`                              | `savesForTheShutdownWithoutTheMarkCondition`                                                           |
| S9     | `ShutDownWorkspace.java:67-68`                                                   | Listar antes de marcar                         | `shutsDownWhatWasWrittenJustBeforeTheMark`                                                             |
| S10    | `ShutDownBoardWorkspace.java:51-52`                                              | Listar antes de marcar                         | `disablesTheScheduleWrittenJustBeforeTheMark`                                                          |
| S11    | `ShutDownBoardWorkspace.java:94`                                                 | `save`                                         | `disablesTheSchedulesAndKeepsTheEventAutomations`                                                      |
| S12    | `CreateInboundIntegration.java:144`                                              | Não apagar o client                            | `aWriteRefusedByTheDeletedWorkspaceDeletesTheClient`                                                   |
| S13    | `CreateInboundIntegration.java:148`                                              | Tirar o aviso                                  | `aClientThatCannotBeDeletedIsHandedOverById`                                                           |
| S14    | `RefusedWrites.java:37` (nos dois serviços)                                      | Tirar a medida                                 | `refusesToCreate...`, `refusesToChange...` no `integration`; o do `board` em `AutomationsResourceTest` |
| S15    | `RefusedWrites.java:35`                                                          | Tirar o log                                    | Os mesmos                                                                                              |
| S16    | `LoggedOrphanedClients.java:22`                                                  | `warnf`                                        | `logsTheClientLeftBehindAsAnErrorWithItsIdOnly`                                                        |
| N1     | `IC/AcceptInboundMessage.java:84-85`                                             | Tirar a conferência                            | `refusesAMessageForAWorkspaceMarkedAsDeleted`                                                          |
| N2     | `IC/AttemptDelivery.java:97-103`                                                 | Reservar sempre                                | `doesNotSendForAWorkspaceMarkedAsDeleted`                                                              |
| N3     | `BC/RunScheduledAutomations.java:122-125`                                        | Sempre `runLive`                               | `doesNotFireForAMarkedWorkspace`                                                                       |
| N4     | `BC/OccurrenceAdmission.java:109-111`                                            | Tirar o `if`                                   | `dropsTheOccurrenceOfAMarkedWorkspaceWithoutACard`                                                     |
| N5     | `BC/ReconcileCapacityWaits.java:220-223` e, à parte, `245-248`                   | Sempre o caminho do ativo                      | `theReconcilerSkipsTheQueueAndTheExpiryOfAMarkedWorkspace`                                             |
| N6     | `BC/AdmitCapacityWaits.java:94-98`                                               | Sempre `admitted`                              | `theStreamDoesNotAdmitTheWaitOfAMarkedWorkspace`                                                       |
| N7     | `BC/RunAutomations.java:150-156`                                                 | Sempre `run`                                   | `runsNoActionInAMarkedWorkspace`                                                                       |
| N8     | `BC/CreateCardFromIntegration.java:80-84` e `CreateCardForEventStart.java:86-90` | Sempre criar                                   | `createsNoCardForAMarkedWorkspace`, nos dois testes                                                    |
| N9     | `RC/RecordRunStart.java:86`                                                      | Tirar a conferência                            | `createsNoRunForAMarkedWorkspace`                                                                      |
| N10    | `RC/RecordChildRun.java:71`                                                      | Tirar a conferência                            | `recordsNoChildInAMarkedWorkspace`                                                                     |
| N11    | `RC/ActivateStartSubscriptions.java:177`                                         | Tirar a conferência                            | `subscribesNothingInAMarkedWorkspace`                                                                  |
| N12    | `RC/MigrationConductor.java:406`                                                 | Tirar a conferência                            | `createsNoRunForTheMigrationOfAMarkedWorkspace`                                                        |
| N13    | `WorkspaceDeletedRoute.java:63`                                                  | Marcar depois de cancelar                      | `marksTheWorkspaceBeforeCancellingAndFinishesOnTheNextDelivery`                                        |
| N14    | `CognitoClientRemoval.java:45`                                                   | Não confirmar o pool                           | `failsWhenThePoolThatWouldHoldTheClientIsMissing`                                                      |
| N15    | `WorkspaceStatusAnswers.java:43`                                                 | `return true`                                  | `failsForANotFoundThatIsNotTheOneOfTheAccess`                                                          |
| N16    | `WorkspaceStatusResource.java:50`                                                | Tirar o escopo                                 | `refusesTheMachineWithoutTheStatusScopeAndCountsTheRefusal`                                            |
| N17    | `TraceCleaning.java`, registro do exportador                                     | Não decorar                                    | `sendsTheCollectorOnlyCleanSpans`, em cada aplicação                                                   |
| N18    | `tracing.go` dos dois serviços Go, `cleanedBatcher`                              | Usar o exportador cru                          | `TestStartTracingEnviaAoCollectorSoSpanLimpo...`                                                       |
| **X1** | `UseCases` do `board/consumer`, do `run/worker` e do `integration/consumer`      | Usar o construtor curto                        | **Nenhum** (A3)                                                                                        |
| **X2** | `BC/ReconcileCapacityWaits.java:315`                                             | Listas vazias                                  | **Nenhum** (M1)                                                                                        |
| **X3** | `BC/OccurrenceAdmission.java:127-132`                                            | Qualquer troca no tratamento da falha da marca | **Nenhum** (M3)                                                                                        |

## O que pedir para rodar

1. Depois de A4 e A5: `:access:test`, `:access-consumer:test` e `:run-consumer:test`.
2. `InterpreterWorkflowChildrenTest` inteira, com o `FakeActivities.java` atual.
3. Depois do `backend-1-3c`: os três testes de `refusesEveryInvalidDeletionWithoutAnyEffect` e o `logsTheProgressOfTheDeletionThatFailed`.
4. `TraceCleaningTest`, para confirmar que o vermelho de `tracing2.log` foi resolvido.
5. As sabotagens N1 a N18 e X1 a X3. As três X devem passar sem ninguém notar: servem para confirmar a falta de teste.
6. O roteiro de exclusão no Floci, só depois de corrigir A2.

## Partes certas, e como conferi

- **Marca**: gravação que não sobrescreve e leitura consistente nos três serviços (código e `DynamoWorkspaceClosuresTest` de cada um).
- **Ordem**: marca antes do desligamento e do cancelamento (`ShutDownWorkspace.java:67`, `ShutDownBoardWorkspace.java:51`, `WorkspaceDeletedRoute.java:63`).
- **Todas as páginas de quadros** são percorridas (`ShutDownBoardWorkspace.java:59-70`).
- **Webhook**: conferido antes da reserva, sem gastar tentativa.
- **Segredo**: não encontrei segredo nem texto de pessoa nos logs e medidas novos.
- **Permissões**: não encontrei ação além da necessária nas mudanças de IAM.

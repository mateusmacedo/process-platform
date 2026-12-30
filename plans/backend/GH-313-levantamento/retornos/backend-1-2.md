# Retorno do backend: pacote 1, passos 1.2 e 1.3

Base: worktree `GH-322`, sobre `821c2de70`. **Nada compilado nem testado** (Gradle é de quem orquestra). Sem commit.

## integration (pronto para compilar e testar)

### Arquivos

- `core`: `DeletedWorkspaces`, `ShutDownWorkspace`, `AcceptInboundMessage`, `AttemptDelivery`, `InboundIntegration`, `WebhookSubscription`, `InboundIntegrations`, `WebhookSubscriptions`.
- `packages/integration-persistence`: `DynamoWorkspaceClosures` (novo), `DynamoInboundIntegrations`, `DynamoWebhookSubscriptions`, `InboundItems` (`credentialErasedAt`).
- API: `adapters/out/rest/AccessWorkspaceStatus` (novo), `adapters/in/rest/InboundEventsResource` (log e medida), `config/UseCases`.
- consumer: `adapters/out/rest/AccessWorkspaceStatus` e `adapters/out/identity/CognitoClientRemoval` (novos), `InboxHandler`, `DeliveriesHandler`, `config/UseCases`, `application.properties`.
- `packages/machine-client`: `WorkspaceStatusAnswers` (novo; pedido ao team-lead).

### Assinaturas novas para o qa

- `ShutDownWorkspace.execute(WorkspaceClosure, ShutDownWorkspace.Progress)`; `Progress.report()`.
- `InboundIntegration.withCredentialErased(Instant)`.
- `InboundIntegrations.disable` e `markCredentialErased`, `WebhookSubscriptions.disable`: agora abstratos.
- `InboxHandler(ObjectMapper, FanOutEvent, ShutDownWorkspace)` (público, `@Inject`) e `InboxHandler(ObjectMapper, FanOutEvent, ShutDownWorkspace, MetricLines, Clock)` (pacote).
- `DeliveriesHandler(ObjectMapper, AttemptDelivery, MetricLines)` (pacote).
- `DynamoWorkspaceClosures(DynamoDbAsyncClient, TableName)`.
- `CognitoClientRemoval(CognitoIdentityProviderAsyncClient, String userPoolId)` (pacote).
- `AccessWorkspaceStatus(WorkspaceStatusClient)` (pacote), um na API e um no consumer.
- `WorkspaceStatusAnswers.isDeleted(Uni<Void>)`.

Construtores antigos mantidos por uso em teste: `InboxHandler(ObjectMapper, FanOutEvent)` e o de 4 argumentos (sem o desligamento, a exclusão volta à fila), `AttemptDelivery` de 6 e `AcceptInboundMessage` de 4 (ambos sem conferência).

### Depende do qa

- `integration/src/test`: os `@QuarkusTest` da entrada externa (`InboundEventsResourceTest`, `InboundEventsAccessTest`) precisam de `@Mock` de `WorkspaceClosures` e de `WorkspaceStatusQuery`; sem eles, a consulta vai a `localhost:1` e a resposta vira 503 (previsão, não executada).

### Decisões

| Questão                                                               | Opções                                                                       | Escolhida e porquê                                                     | Fonte                                 |
| --------------------------------------------------------------------- | ---------------------------------------------------------------------------- | ---------------------------------------------------------------------- | ------------------------------------- |
| Quem apaga o client no consumo                                        | mover `CognitoMachineClients` para a lib; adaptador só de apagar no consumer | adaptador no consumer                                                  | entrada 27                            |
| Onde mora a leitura 204/404                                           | 4 cópias; helper na `machine-client`                                         | helper, para a regra viver num lugar                                   | desenho D14                           |
| Contagens da entrega que falha                                        | sem linha; `Report` na exceção; objeto `Progress` passado ao caso de uso     | `Progress`: não muda a assinatura dos testes                           | desenho, seção 5                      |
| Item com credencial apagada e ainda ligado                            | pular o item; conferir os dois passos à parte                                | à parte: a queda entre apagar e desligar não deixa a integração ligada | D18                                   |
| `disable` sobe a revisão                                              | sim; não                                                                     | sim: um `PUT` com `If-Match` antigo deixa de religar                   | `InMemoryInboundIntegrations.disable` |
| `X-Request-Id` na consulta                                            | cabeçalho vazio; MDC na API                                                  | MDC na API; nada no consumer, que não tem pedido                       | `RequestIds`                          |
| Corpo do evento ilegível (`workspaceId` diferente ou sem `deletedBy`) | confirmar; devolver à fila                                                   | devolver, até a DLQ                                                    | `WorkspaceDeletedRoute` do `run`      |

### Gradle

```bash
./gradlew --no-daemon :integration-core:spotlessApply :integration-persistence:spotlessApply :integration:spotlessApply :integration-consumer:spotlessApply :machine-client:spotlessApply
./gradlew --no-daemon :integration-core:test
./gradlew --no-daemon :integration-persistence:test
./gradlew --no-daemon :integration:test
./gradlew --no-daemon :integration-consumer:test
```

### Não conferido

- Compilação, partida das aplicações e testes.
- A leitura do corpo do 404 pelo REST Client (`readEntity`) contra um `access` real.
- `ResourceNotFoundException` do Floci ao apagar client que não existe.

## board (pronto para compilar e testar)

### Arquivos

- `core`: `DeletedWorkspaces`, `ShutDownBoardWorkspace`, `RunScheduledAutomations`, `RunAutomations`, `AdmitCapacityWaits`, `ReconcileCapacityWaits`, `OccurrenceAdmission`, `CreateCardFromIntegration`, `CreateCardForEventStart`, `Handling`.
- `packages/board-persistence`: `DynamoWorkspaceClosures` (novo; `pk=WS#<ws>#CLOSED`, `sk=CLOSED`).
- consumer: `adapters/out/rest/AccessWorkspaceStatus` e `adapters/in/WorkspaceRefusals` (novos), `InboxCommands`, `OutboxFacts`, `OccurrenceLines`, `ScheduleSweepHandler`, `ReconcilerHandler`, `config/UseCases`.

### Assinaturas novas para o qa

- `InboxCommands(..., SwapCardRun, ShutDownBoardWorkspace, WorkspaceClosures)` (9 argumentos, `@Inject`).
- `OutboxFacts(..., ObjectMapper, WorkspaceClosures)` (5 argumentos, `@Inject`).
- `ReconcileCapacityWaits.Report(..., List<WorkspaceId> closed)`; o de 6 continua.
- `RunScheduledAutomations.ScheduleRun(..., Optional<WorkspaceId> closed)`; o de 7 continua.
- `Handling.WORKSPACE_DELETED` (público).
- A resposta da varredura de agendas ganhou o campo `workspaceDeleted`.

Os construtores antigos ficaram, por uso em teste: os de `InboxCommands` (5, 6 e 7) e o de 4 de `OutboxFacts`, e os do núcleo sem `DeletedWorkspaces`.

### Depende do qa

- Os `@QuarkusTest` do consumer que passam pelo stream ou pela fila (`StreamHandlerWiringTest`, `ReconcilerHandlerWiringTest`, `CommandsHandlerWiringTest`, `OutboxWiringTest`, `StreamTracingTest`, `MessageTracingTest`) podem precisar de `@Mock` de `WorkspaceClosures` e de `WorkspaceStatusQuery` (previsão, não executada).

### Decisões

| Questão                           | Opções                                                                                        | Escolhida e porquê                                                                                                                                                 | Fonte                                         |
| --------------------------------- | --------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------- |
| Linha de `status unavailable`     | no `OccurrenceLines` e no reconciliador, com `effect`; no adaptador da consulta, sem `effect` | no adaptador: o núcleo recupera a falha e não há sinal até o gatilho sem mudar tipos; **diverge do desenho** (falta o `effect`; o grupo de log da função o indica) | desenho, linha 233                            |
| Recusa de automação visível       | mudar o retorno de `RunAutomations.execute`; ler a marca no consumer                          | ler a marca: não quebra os testes; custa um `GetItem` a mais por fato automatizável                                                                                | `RunAutomations` devolve lista vazia          |
| Recusa no reconciliador           | não registrar; campo `closed` no `Report` e na agenda                                         | campo, com os construtores antigos                                                                                                                                 | rule `observability-delivery`                 |
| Espera de ocorrência sem resposta | falhar a varredura; deixar a espera                                                           | deixar, como o teste pede                                                                                                                                          | `AdmitWaitingOccurrencesDeletedWorkspaceTest` |
| Sort key da marca                 | partição do workspace; partição própria                                                       | própria (`#CLOSED`), fora das consultas de prefixo                                                                                                                 | `BoardTable`                                  |

### Gradle

```bash
./gradlew --no-daemon :board-core:spotlessApply :board-persistence:spotlessApply :board-consumer:spotlessApply
./gradlew --no-daemon :board-core:test
./gradlew --no-daemon :board-persistence:test
./gradlew --no-daemon :board-consumer:test
./gradlew --no-daemon :board:test
```

### Não conferido

- Compilação, testes e partida do consumer (injeção de `DeletedWorkspaces` e do REST Client).

## run (pronto para compilar e testar)

### Arquivos

- `core`: `DeletedWorkspaces` (`contains` e `refuseDeleted`), `RecordRunStart`, `RecordChildRun`, `MigrationConductor`, `ActivateStartSubscriptions`.
- `packages/run-persistence`: `DynamoWorkspaceClosures` (novo).
- worker: `WorkspaceDeletedRoute`, `DeletedWorkspaceMessages` (novo), `StartRequestedRoute`, `BindingActivatedRoute`, `MigrateRunRoute`, `RunSwappedRoute`, `EngineActivities`, `InterpreterWorkflow`, `adapters/out/rest/AccessWorkspaceStatus` (novo), `config/UseCases`, `application.properties`.

### Assinaturas novas para o qa

- `WorkspaceDeletedRoute(CancelWorkspaceRuns, RemoveStartSubscriptions, WorkspaceClosures)` (`@Inject`); o de 2 continua, sem a marca.
- Tipo da falha da atividade: `WorkspaceDeleted`, não repetível.
- Falta teste da marca gravada antes do cancelamento na rota e do workflow com o filho recusado.

### Depende do qa

- `@QuarkusTest` do worker que passe por rota ou caso de uso com a conferência pode precisar de `@Mock` de `WorkspaceClosures` e `WorkspaceStatusQuery`.

### Decisões

| Questão                            | Opções                      | Escolhida e porquê                                                                                          | Fonte                            |
| ---------------------------------- | --------------------------- | ----------------------------------------------------------------------------------------------------------- | -------------------------------- |
| Onde confirmar a mensagem recusada | `InboxPoller`; em cada rota | rota, por um helper comum                                                                                   | pedido, decisão 20               |
| Onde registrar a recusa do filho   | workflow; atividade         | atividade: o workflow repete no replay                                                                      | ADR 0056                         |
| Workflow com o filho recusado      | falhar; seguir sem o filho  | seguir: `dispatch` devolve lista vazia e a etapa fica aberta                                                | pedido                           |
| Versão do workflow (`getVersion`)  | marcar; não marcar          | não marcar: o caminho novo só existe quando a atividade falha com o tipo novo, que histórico antigo não tem | `InterpreterWorkflow.startChild` |

### Risco a avaliar

- Renovação de histórico com a etapa de filho recusada: a etapa fica aberta, fora de `dispatched` e de `children`, até o cancelamento; não testado.
- (resolvido abaixo) Migração cujo destino é recusado fica no estado anterior a `STARTED`; o reconciliador pode tentar de novo a cada rodada e registrar o aviso. Não conferi se o cancelamento das execuções do workspace encerra o registro da migração.

### Gradle

```bash
./gradlew --no-daemon :run-core:spotlessApply :run-persistence:spotlessApply :run-worker:spotlessApply
./gradlew --no-daemon :run-core:test
./gradlew --no-daemon :run-persistence:test
./gradlew --no-daemon :run-worker:test
./gradlew --no-daemon :run:test
```

### Não conferido

- Compilação, testes e partida do worker.
- Se o README de variáveis e o IAM do `run-worker` precisam de algo além do escopo que o devops já concedeu.

## Correções depois da revisão (depois do aviso de integration e board prontos: recompilar os dois)

- `integration` API e consumer, `AccessWorkspaceStatus`: faltavam a medida `WorkspaceStatusUnavailable` e a linha `Workspace status unavailable effect=…` (`inbound` na API, `webhook` no consumer). O `DeliveriesHandler` deixou de repetir `effect` e `workspaceId` na linha de falha da entrega.
- `board`, `ReconcileCapacityWaits`: a situação é perguntada uma vez por workspace em cada rodada, inclusive quando falha.
- Conferido por leitura: o `askedAgain` só repete falha sem resposta, e o 404 passa direto para o `WorkspaceStatusAnswers`; a chave `eventId:automationId` cabe nos 128 caracteres do `IdempotencyKey`; `disable` das integrações grava um item só, como o que a consulta por client lê; `dispatch` só roda quando a etapa abre, sem repetir a atividade a cada volta; `InMemoryInboundStore` e `InMemoryWebhookStore` já têm `disable` e `markCredentialErased`.

## Para decisão do team-lead

- (resolvido abaixo) A linha do `board` saía sem `effect`, contra a linha 233 do desenho: o adaptador não sabe qual efeito perguntou. Recomendo aceitar; a alternativa é a porta receber o efeito.
- `WorkspaceStatusAnswers` em `packages/machine-client` fica fora das linhas 1.2 e 1.3 da seção 7: confirmar.
- `MetricLines` é campo estático em `WorkspaceRefusals`, `DeletedWorkspaceMessages` e `EngineActivities`, para não mudar construtores que os testes usam: o qa não troca a medida nesses três.

## Credencial: duas correções pedidas pelo team-lead (integration)

- Porta nova `MachineClientRemoval { delete }`, que `MachineClients` estende. `ShutDownWorkspace` e o `CognitoClientRemoval` do consumer dependem só dela; o `create` que lançava exceção saiu.
- `CognitoClientRemoval` e `CognitoMachineClients`: no `ResourceNotFoundException`, `DescribeUserPool` confirma o pool antes de contar como apagado; qualquer falha da confirmação vira `identityProviderUnavailable`. Prazos já vinham do `application.properties` (`quarkus.cognito-user-pools.api-call-*`: 2 s e 5 s).
- **devops:** permissão nova `cognito-idp:DescribeUserPool`, só no ARN do pool, na role da API e na do consumer.
- **qa:** em `CognitoMachineClientsTest`, `deleteSucceedsWhenTheClientIsAlreadyGone` e `...WrappedInACompletionException` precisam do stub de `describeUserPool` (compilam e falham sem ele). Falta o caso do pool ausente e o teste do `CognitoClientRemoval`.

## Os quatro pontos do team-lead

1. **`effect` no `board`.** `DeletedWorkspaces.contains` transforma a falha da consulta em `WorkspaceStatusUnanswered` (subclasse de `IllegalStateException`, com o workspace e a causa). O adaptador não registra mais; quem registra é o gatilho, por `WorkspaceRefusals.unanswered(effect, falha)`, com log e medida: `card` (`InboxCommands` e `OccurrenceLines`), `schedule` (`ScheduleSweepHandler`), `capacity` (`ReconcilerHandler`).
2. **Uma leitura só na automação.** `RunAutomations.execute(command, Refusal)`; saíram as leituras extras e o `WorkspaceClosures` de `InboxCommands` (construtor `@Inject` com 8) e de `OutboxFacts` (com 4).
3. **Migração com destino recusado.** O cancelamento não encerra o registro (`CancelWorkspaceRuns.java:104-120` só pede o cancelamento das execuções). Agora `MigrationConductor.opened` leva o registro a `FAILED` com motivo `workspace_deleted` (`MigrationRecord.abandonedByWorkspaceDeletion`, permitido depois do ponto sem volta); rotas e `MigrationReconcileCheck` registram `effect=run`.
4. **Mãe com etapa de filho sem filho: termina.** O cancelamento passa por `InterpreterWorkflow.java:599-614` (ou `:1885-1886`): `closeChildrenOnCancel` (`:3201`) só percorre `children`, e `calls.close(CANCELLED)` não depende das etapas abertas. Lido, não testado.

### Assinaturas novas para o qa (além das anteriores)

- `AutomationRunsStub` e os testes que simulam ou capturam `RunAutomations.execute(command)` em `InboxCommands*` e `OutboxFacts*` precisam passar a `execute(any(), any())`: sem isso o mock devolve nulo.
- `Report` de `ReconcileCapacityWaits` ganhou `unanswered`; `ScheduleRun` ganhou `unanswered`; `OccurrenceOutcome` ganhou `Optional<WorkspaceStatusUnanswered>` (os construtores anteriores dos três continuam); `ReconcileMigrations.Report` ganhou `closed`.
- `Handling.STATUS_UNANSWERED`: a admissão de ocorrência devolve um resultado `ignored` e para a fila.
- Sem teste: registro da migração em `FAILED`, linhas com `effect`, resultado sem resposta na admissão.

### Construtores sem a conferência do workspace

`RecordRunStart`, `RecordChildRun`, `MigrationConductor`, `ActivateStartSubscriptions`, `AdmitCapacityWaits`, `CreateCardFromIntegration`, `OccurrencePorts`, `ReconcileCapacityWaits`, `RunAutomations`, `RunScheduledAutomations`, `AcceptInboundMessage` e `AttemptDelivery` têm construtor com `none()`; `WorkspaceDeletedRoute` tem o de 2 argumentos, que não grava a marca. Conferi que os `UseCases` de produção passam a conferência e que o CDI usa o construtor `@Inject`. Um uso novo pelo construtor curto compila sem erro e sem recusa: recomendo removê-los numa passada do qa sobre os testes.

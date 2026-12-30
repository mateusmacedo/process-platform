# Retorno do backend: pacote 1, passo 0 e rota de situação do `access`

Base: worktree `GH-322`. **Nada foi compilado nem testado** (Gradle é de quem orquestra). Sem commit.

## Assinaturas prontas (passo 0)

Pacotes: `dev.processplatform.<serviço>.core`. "UOE" = o corpo lança `UnsupportedOperationException("GH-322")`.

### Comum a `integration`, `board` e `run`

- `domain.model.WorkspaceClosure(WorkspaceId workspace, PersonId deletedBy, String eventId, Instant closedAt)`
- `domain.port.out.WorkspaceClosures`: `Uni<Void> record(WorkspaceClosure)`, `Uni<Boolean> isClosed(WorkspaceId)`
- `domain.port.out.WorkspaceStatusQuery`: `Uni<Boolean> isDeleted(WorkspaceId)` (falha = indisponível)
- `application.service.DeletedWorkspaces(WorkspaceClosures, WorkspaceStatusQuery)`: `contains` (UOE); no `board`, também `marked` (UOE). `none()` é package-private e é o que os construtores antigos usam.

### `integration`

- `ShutDownWorkspace(WorkspaceClosures, InboundIntegrations, MachineClients, WebhookSubscriptions, Clock)`; `execute(WorkspaceClosure)` (UOE) → `Report(int erased, int integrations, int subscriptions)`
- `AcceptInboundMessage(..., Clock, DeletedWorkspaces)`; `AttemptDelivery(..., DoubleSupplier, DeletedWorkspaces)`; `AttemptDelivery.Outcome.WORKSPACE_DELETED`
- `InboundIntegration`: componente novo `Instant credentialErasedAt` (nulo = não apagada), com o construtor antigo; `disabled(PersonId, Instant)` (UOE)
- `WebhookSubscription.disabled(PersonId, Instant)` (UOE)
- `IntegrationError.Code.WORKSPACE_DELETED` (valor `forbidden`, 403) e `WORKSPACE_STATUS_UNAVAILABLE` (valor `workspace_status_unavailable`, 503); fábricas `workspaceDeleted()` e `workspaceStatusUnavailable(Throwable)`; casos no `ErrorMapper`

### `board`

- `ShutDownBoardWorkspace(WorkspaceClosures, Boards, Automations, Clock)`; `execute` (UOE) → `Report(int automations)`
- Construtor com `DeletedWorkspaces` no fim: `RunAutomations`, `AdmitCapacityWaits`, `ReconcileCapacityWaits`, `RunScheduledAutomations`, `CreateCardFromIntegration`
- `OccurrencePorts`: componente novo `deletedWorkspaces` (vale para `CreateCardForEventStart` e `OccurrenceAdmission`), com o construtor de 6
- `RunScheduledAutomations.Outcome.WORKSPACE_DELETED`

### `run`

- Construtor com `DeletedWorkspaces` no fim: `RecordRunStart`, `RecordChildRun`, `MigrationConductor` e `ActivateStartSubscriptions` (os três últimos pela decisão 20 do `GH-313-relatorio-de-decisoes.md`)
- `RunError.Code.WORKSPACE_DELETED` (valor `forbidden`), `RunError.workspaceDeleted()` e o caso no `ErrorMapper` do `run`
- A reação da mãe à recusa e o comportamento das filas estão na seção "Leitura para o 1.3".

### Libs

- `machine-client`: `WorkspaceStatusClient` (`configKey = "access-status"`, `Uni<Void> status(workspaceId, requestId)`)
- `outbox`: `MetricLines.DELETED_WORKSPACE_REFUSALS` e `WORKSPACE_STATUS_UNAVAILABLE`

### Portas existentes com método `default` que lança (o qa migra os falsos)

- `InboundIntegrations.disable(next, expectedRevision)` e `markCredentialErased(expected, at)`
- `WebhookSubscriptions.disable(next, expectedRevision)`

Os adaptadores Dynamo reais também ficam no `default` até o 1.2.

## Rota `GET /workspaces/{id}/status` (1.2a): completa, não compilada

- `CheckWorkspaceStatus` (núcleo), `WorkspaceStatusResource` (204; 404 `not_found`; 403 sem o escopo), ligação no `UseCases`.
- `MachineCaller.requireStatusScope()`; `AcceptedToken` aceita um conjunto de clients.
- `access.machine.client-id` → `access.machine.client-ids` (env `ACCESS_MACHINE_CLIENT_IDS`, lista); `access.machine.status-scope`; `tenant-paths` com `/workspaces/*/status`; linha `%test` trocada.
- **OpenAPI não foi editado à mão**: `./gradlew --no-daemon :access:quarkusBuild` regenera `apps/backend/access/openapi/openapi.yaml`; conferir o diff (rota nova, 204/403/404).

## Manifestos e configuração

- `build.gradle`: `machine-client` (rest-client-jackson, oidc-client, oidc-filter como `api`), `board/consumer`, `integration`, `integration/consumer` (também cognito). `run/worker` não mudou.
- **Dependências mudaram** (há `gradle.lockfile` já alterado na worktree, feito por outro; **não conferido** se está completo) em: `machine-client`, `board-consumer`, `integration`, `integration-consumer`, `task` e `run-worker` (os dois últimos por herdarem da lib). Sem isso o lock estrito recusa o build:

```bash
./gradlew --no-daemon resolveAndLockAll --write-locks
./gradlew --no-daemon -Pruntime=container :<serviço>:resolveAndLockAll --write-locks
./gradlew --no-daemon --write-verification-metadata sha256 classes testClasses spotlessCheck :<serviço>:quarkusBuild
```

- `application.properties` de `board/consumer`, `integration` e `integration/consumer`: bloco do client de máquina e `%test`, necessário porque o bean `MachineSecret` da lib exige `machine-client.secret-arn` na partida. Envs novas: `{BOARD,INTEGRATION}_{ACCESS_URL,OAUTH_BASE_URL,MACHINE_CLIENT_ID,MACHINE_SECRET_ARN}`.

## Atenção de quem orquestra

1. **`rest-errors` saiu dos consumidores** (decisão 22): `board-consumer` e `integration-consumer` não a declaram, e a consulta deles não repete na hora. A API do `integration` continua com ela.
2. **A partida das aplicações não foi conferida**: rodar os testes existentes de `integration`, `integration-consumer`, `board-consumer`, `task`, `run-worker` e `access`.
3. O `run-worker` ainda não tem `quarkus.rest-client.access-status.url` nem o escopo `workspaces.status` (fica para o 1.2, junto do adaptador; pedir o escopo antes do Terraform quebraria o token de hoje).
4. Neste passo, `WorkspaceDeletedRoute`, `InboxHandler`, `InboxCommands` e os `UseCases` não ganharam nada (não há adaptador). Por isso o caso 6 do qa **no nível do handler** (corpo diferente do envelope, marca antes de desligar) ainda não tem assinatura; no núcleo, tem.
5. As três aplicações (`board-consumer`, `integration`, `integration-consumer`) não sobem no Floci sem as envs novas, que não têm valor padrão: código e Terraform vão no mesmo PR.
6. Não conferidos: o comando de regeneração do OpenAPI (o `README.md:70` só diz que é gerado no build) e a leitura de `Optional<List<String>>` com padrão vazio.

## Depende de outro papel

- **qa**: `access/src/test/.../OtherClaimPathProfile.java:23` ainda usa `access.machine.client-id` (trocar por `client-ids`); exclusão de `GET /workspaces/{}/status` em `backoffice-bff/.../access_directory_test.go`; testes da rota.
- **devops**: `ACCESS_MACHINE_CLIENT_ID` → `ACCESS_MACHINE_CLIENT_IDS` (`envs/local/access`) e `apps/backend/access/README.md:133` e `:165`, no mesmo PR da imagem; envs e IAM dos consumidores; escopo `workspaces.status`.

## Leitura para o 1.3 (só leitura, nada executado)

Abreviação: `…/adapters` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters`.

### A mãe diante da recusa do subprocesso

- A mãe chama a atividade de forma síncrona antes de criar o workflow filho: `…/adapters/in/engine/InterpreterWorkflow.java:2863`.
- `recordChild` usa `ACTIVITY_OPTIONS`, sem máximo de tentativas nem erro não repetível (`…/in/engine/RunActivityCalls.java:61-66`), e a atividade não trata o erro (`…/in/engine/EngineActivities.java:169-180`). **Como está, o `RunError.workspaceDeleted()` seria repetido sem fim**, a cada 1 min no máximo.
- O cancelamento da mãe **não fica preso**: ele é `stub.cancel()` (`…/out/engine/TemporalExecutionEngine.java:480`), a opção não define `cancellationType` (vale o padrão do SDK, `TRY_CANCEL`, **não conferido em execução**), e a falha cai no `catch (TemporalFailure)` que fecha a execução (`InterpreterWorkflow.java:598-613`). Mas o cancelamento pode demorar (mãe em migração, `CancelWorkspaceRuns.java:118-119`) ou não vir, e aí a repetição não termina.
- **Recomendação para o 1.3**: a atividade converte `RunError.Code.WORKSPACE_DELETED` em `ApplicationFailure` não repetível, com tipo próprio; o `startChild` captura esse tipo, não cria o filho e deixa a etapa aberta até o cancelamento. Devolver normalmente não serve: a mãe criaria o filho sem registro. Falha não repetível sem captura derruba o workflow (`:599-600`). Mudar o retorno da atividade de `void` para outro tipo afetaria o replay. O efeito exato que o `startChild` devolve na recusa fica para o 1.3, com teste de replay.
- **Assinatura do núcleo: não precisa de resultado próprio.** O código `WORKSPACE_DELETED` já distingue a recusa; `RecordChildRun.execute` continua `Uni<ProcessRun>`.

### As filas do `run` hoje não confirmam a recusa

- Qualquer falha da rota cai em `failed`, e a mensagem não é apagada: `…/adapters/in/queue/InboxPoller.java:247-251` e `:320-326`. Volta pela visibilidade até a DLQ (5 recepções, pelo desenho 1.5; **não conferido no Terraform**).
- Nenhuma rota captura `RunError`; o único `catch` é o da leitura do envelope (`InboxMessage.java:82`). `StartRequestedRoute.java:62-66` e `BindingActivatedRoute` (`deliver`) deixam o erro subir.
- **No 1.3**: cada rota (ou o `InboxPoller`, num ponto só) precisa transformar `WORKSPACE_DELETED` em sucesso com a linha de recusa. **Para o qa**: o teste da rota espera `deliver` terminar sem falha; hoje falharia.
- `MigrationConductor.advanceUntilWait` devolve `Uni<MigrationRecord>` e `ActivateStartSubscriptions.execute` devolve `Uni<Activation>`: se a recusa vira registro ou erro, o desenho diz erro; **não conferi** como o `MigrationConductor` deve fechar o registro da migração recusada.

## Decisões

| Questão                                       | Opções                                                | Escolhida e porquê                                                                                  | Fonte                                                         |
| --------------------------------------------- | ----------------------------------------------------- | --------------------------------------------------------------------------------------------------- | ------------------------------------------------------------- |
| Onde mora `DeletedWorkspaces`                 | `domain/model`; `application/service`                 | `application/service`: usa portas e colabora com os casos de uso, como `OccurrenceAdmission`        | `board/core/.../application/service/OccurrenceAdmission.java` |
| O que o construtor antigo passa               | nulo; objeto que lança; objeto inerte                 | inerte (`none()`): mantém o comportamento de hoje quando o corpo passar a consultar                 | pedido, item 1                                                |
| Valor do código de consulta sem resposta      | reusar `identity_provider_unavailable`; código novo   | `workspace_status_unavailable`: o desenho só dá o nome da fábrica, e o outro código diz outra causa | desenho 1.5                                                   |
| Código no `run`                               | reusar `FORBIDDEN`; código novo com valor `forbidden` | novo, para log e medida separarem, como no `integration`; custou um caso no `ErrorMapper` do `run`  | desenho 1.5 e 1.8                                             |
| Prazo de leitura da consulta                  | 2 s em tudo; 5 s nas filas e 2 s na entrada externa   | 2 s na API do `integration`, 5 s nos consumidores; não medido no Floci                              | desenho, fim da seção 7                                       |
| Dependências dos consumidores agora ou no 1.2 | agora; depois                                         | agora, porque o pedido só libera os `build.gradle` neste passo                                      | pedido, "Manifestos"                                          |

## Arquivos alterados (`M`) e criados (`??`)

Só os meus. Os `gradle.lockfile` e os arquivos de teste que aparecem no `git status` são de quem orquestra e do qa.

```text
 M apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/AcceptedToken.java
 M apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/AccessTokenClaims.java
 M apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/MachineCaller.java
 M apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/MachineTokenClaims.java
 M apps/backend/access/src/main/java/dev/processplatform/access/config/AccessConfig.java
 M apps/backend/access/src/main/java/dev/processplatform/access/config/UseCases.java
 M apps/backend/access/src/main/resources/application.properties
 M apps/backend/board/consumer/build.gradle
 M apps/backend/board/consumer/src/main/resources/application.properties
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/AdmitCapacityWaits.java
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/CreateCardFromIntegration.java
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/OccurrencePorts.java
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/ReconcileCapacityWaits.java
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/RunAutomations.java
 M apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/RunScheduledAutomations.java
 M apps/backend/integration/build.gradle
 M apps/backend/integration/consumer/build.gradle
 M apps/backend/integration/consumer/src/main/resources/application.properties
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/IntegrationError.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/application/service/AcceptInboundMessage.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/application/service/AttemptDelivery.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/InboundIntegration.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WebhookSubscription.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/port/out/InboundIntegrations.java
 M apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/port/out/WebhookSubscriptions.java
 M apps/backend/integration/src/main/java/dev/processplatform/integration/adapters/in/rest/ErrorMapper.java
 M apps/backend/integration/src/main/resources/application.properties
 M apps/backend/run/core/src/main/java/dev/processplatform/run/core/RunError.java
 M apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/ActivateStartSubscriptions.java
 M apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/MigrationConductor.java
 M apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/RecordChildRun.java
 M apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/RecordRunStart.java
 M apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/ErrorMapper.java
 M packages/machine-client/build.gradle
 M packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java
?? apps/backend/access/core/src/main/java/dev/processplatform/access/core/application/service/CheckWorkspaceStatus.java
?? apps/backend/access/src/main/java/dev/processplatform/access/adapters/in/rest/WorkspaceStatusResource.java
?? apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/DeletedWorkspaces.java
?? apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/ShutDownBoardWorkspace.java
?? apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/model/WorkspaceClosure.java
?? apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/port/out/WorkspaceClosures.java
?? apps/backend/board/core/src/main/java/dev/processplatform/board/core/domain/port/out/WorkspaceStatusQuery.java
?? apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/application/service/DeletedWorkspaces.java
?? apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/application/service/ShutDownWorkspace.java
?? apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/model/WorkspaceClosure.java
?? apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/port/out/WorkspaceClosures.java
?? apps/backend/integration/core/src/main/java/dev/processplatform/integration/core/domain/port/out/WorkspaceStatusQuery.java
?? apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/DeletedWorkspaces.java
?? apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/WorkspaceClosure.java
?? apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/port/out/WorkspaceClosures.java
?? apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/port/out/WorkspaceStatusQuery.java
?? packages/machine-client/src/main/java/dev/processplatform/machine/client/WorkspaceStatusClient.java
```

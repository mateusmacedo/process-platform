# Retorno: lacunas da base de observabilidade nos serviços Java desta sessão

Situação: FINAL

Lacunas 5, 6, 7, 8, 9, 11, 12, 13, 14, 15, 18 e 19 (números da lista da `main`) escritas, com teste e com a documentação acertada. **Nada foi compilado, formatado nem testado** (proibição do pedido): o que segue foi conferido só por leitura. Nenhum commit, nenhuma dependência nova.

As linhas citadas são as de antes do `spotlessApply`, que pode deslocá-las.

Prefixos usados nas citações:

- `W/` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/`
- `WT/` = `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/`
- `C/` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core/`
- `O/` = `packages/outbox/src/main/java/dev/processplatform/outbox/`
- `R/` = `packages/rest-errors/src/main/java/dev/processplatform/rest/errors/`

## O que precisa de atenção antes de validar

1. **Um teste da outra sessão quebra na junção**: `WriteDisputeLinesTest.java:97` (`packages/outbox`, na branch `feat/GH-242-process-collaboration-model`, commit `63627aa6`) espera ` fileId=f-1 taskId=t-1` no texto. Com `taskId` na lista do `LogContext`, o `WriteDisputeLines` dela o leva para o `mdc`, e o texto passa a ter só ` fileId=f-1`. O código dela continua certo; só a expectativa muda. Os dois `LoggedWriteDisputesTest` conferem a chamada com o mapa inteiro, e não o texto: não quebram.
2. **Conflito simples na junção**: `O/MetricLines.java`. A constante `APPLICATION_PROPERTY` virou `APPLICATION` (`O/MetricLines.java:95` e `:174`), e a branch dela ainda usa o nome antigo nas linhas 75 e 153. Outros arquivos que as duas branches mudam: o guia `observabilidade-de-recurso-novo.md`, o ADR 0055 e o `packages/outbox/README.md`.
3. **As citações `arquivo:linha` do guia** batem com o código de agora (340 conferidas por script, linha contra trecho, nenhuma errada). O `spotlessApply` pode deslocar as dos arquivos Java alterados: conferir de novo depois dele.
4. O `spotlessApply` é necessário: há linhas acima de 80 colunas e blocos `implements` escritos à mão.

## Por lacuna

### 5. O id de correlação do `run-worker` ao `process`

- **Feito**: `W/adapters/out/rest/ProcessClient.java:38` e `:46` recebem `@HeaderParam("X-Request-Id")` (constante em `:30`). Quem chama passa a correlação: `W/adapters/out/rest/ProcessApi.java:59` e `:68`; as portas `C/domain/port/out/ProcessVersions.java:17`, `MigrationTargets.java:14` e `MigrationReanalysis.java:17`; e as entradas de atividade `VersionRequest` e `ConnectionRequest`, com `runId` e `correlationId`.
- **Linha ou medida nova**: nenhuma no `run`. No `process`, a `request_completed` da leitura passa a sair com o `requestId` da operação.
- **Testes**: `ProcessApiTest.sendsTheCorrelationOfTheOperationAsTheRequestIdOfEachRead`, `config/TracingTest.sendsTheCorrelationOfTheOperationInTheRequestIdHeader`, `CorrelatedLinesTest.readsTheRequestsOfAHistoryRecordedBeforeTheKeys` e os testes de atividade e de migração ajustados.
- **Limite**: a atividade agendada por um histórico anterior não tem a correlação. O cabeçalho não vai, e o `process` gera um id.

### 6. Chaves nas linhas do workflow e das atividades

- **Feito**: interceptor `W/adapters/in/engine/CorrelatedLines.java:27`, que põe `workspaceId`, `runId` e `operationId` no `mdc` de cada thread do workflow, de cada sinal e update (`:74`) e de cada atividade. Lê as chaves da entrada, por `CorrelatedInput.logFields()` (`W/adapters/in/engine/CorrelatedInput.java:26`). É registrado sempre, com ou sem Collector (`W/adapters/out/engine/TemporalConnection.java:82` e `:86`).
- Entradas que somam chave: `Rejection` (`taskId`), `SignalRejection` e `MessageRejection` (`activationId`), `ResolutionRejection` (`incidentId`), `ChildRecord` (`activationId`, `childRunId`) e `ConnectionRequest` (`connectionId`).
- As linhas do reconciliador levam a execução e a rodada (`W/adapters/in/engine/ClosedRunsCheck.java:65`, `:75` e `:86`).
- **Linha nova**: nenhuma. A linha da falha da atividade, que é do SDK, passa a sair com as chaves, porque o interceptor não as tira no fim: quem limpa é o SDK.
- **Testes**: `CorrelatedLinesTest` (6 casos), `WorkflowTracingTest.keepsTheKeysInTheLinesWithAndWithoutACollector`, `ClosedRunsCheckTest.eachLineOfTheRoundLeadsToTheRunAndToTheRound`. O `WorkflowTracingReplayTest` passa a rodar com os dois interceptors.
- **Determinismo**: o interceptor não gera comando nem marcador. `CorrelatedLinesTest.theKeysDoNotEnterTheJsonOfTheHistory` prova que as chaves não entram no JSON do histórico.

### 7. Chaves nas linhas do cliente do Temporal

- **Feito**: a porta `C/domain/port/out/ExecutionEngine.java` recebe o `CommandContext` em `cancel` (`:63`), `terminate` (`:69`), `pause` (`:71`), `resume` (`:73`), `confirmMilestone` (`:78`) e `expireCapacityWait` (`:87`). O adaptador escreve as quatro linhas por um ponto só, `W/adapters/out/engine/TemporalExecutionEngine.java:423`, chamado em `:400`, `:409`, `:412` e `:494`.
- **Linhas**: `INFO`, textos de antes, agora com `workspaceId`, `runId` e `operationId` no `mdc`. A do encerramento ganhou `run=` no texto, que não tinha.
- **Teste**: `TemporalExecutionEngineTest.keepsTheKeysOfTheCauseInTheRequestsThatChangeNothing`.

### 8. Linha do incidente que não tinha

`WARN`, pelo logger do workflow, com `incidentId` e `activationId` no `mdc` (e `childRunId` na da filha), em `W/adapters/in/engine/Incidents.java`:

| Quando                                   | Linha                                                                                                   | Onde   |
| ---------------------------------------- | ------------------------------------------------------------------------------------------------------- | ------ |
| O prazo da tarefa venceu                 | `Tarefa vencida; a etapa para num incidente run= ativação= origem= operação=`                           | `:85`  |
| A execução filha falhou ou foi cancelada | `Execução filha não concluída; a etapa para num incidente run= ativação= origem= filha= fim= operação=` | `:102` |
| A espera por vaga venceu                 | `Vaga vencida; o marco para num incidente run= ativação= origem= marco= operação=`                      | `:117` |

- As linhas de incidente que já existiam (erro sem captura, atividade, atividade que não saiu, efeito incerto) ganharam as mesmas chaves (`W/adapters/in/engine/InterpreterWorkflow.java:1180`, `:2010`, `:2190` e `:2301`), sem mudar o texto.
- **Testes**: `InterpreterWorkflowIncidentsTest.theExpiredTaskLeavesAWarningThatLeadsToTheIncident`, `.theExpiredCapacityWaitLeavesAWarningAndItsRepetitionALineAndAMeasure` e `InterpreterWorkflowChildrenTest.theFailedChildLeavesAWarningThatLeadsToItAndToTheIncident`.

### 9. Repetição descartada em silêncio

| Quando                      | Linha (`INFO`)                                                                   | Medida                     | Onde                                                                  |
| --------------------------- | -------------------------------------------------------------------------------- | -------------------------- | --------------------------------------------------------------------- |
| Resposta de marco repetida  | `Resposta de marco descartada; nada muda run= marco= evento= motivo= operação=`  | `MilestoneAnswerDiscarded` | `ExchangedEvents.java:164`, chamado em `InterpreterWorkflow.java:731` |
| Vencimento de vaga repetido | `Vencimento de vaga descartado; nada muda run= marco= evento= motivo= operação=` | `CapacityExpiryDiscarded`  | `ExchangedEvents.java:173`, chamado em `InterpreterWorkflow.java:722` |

- As medidas valem 1 e levam `milestone` e `reason` (`repeated`), por `WorkflowMeasures.java:49` e `:54`; não repetem no replay.
- **Testes**: `InterpreterWorkflowIncidentsTest.theRepeatedAnswerOfAMilestoneLeavesALineAndAMeasure`, o da vaga acima e `ExchangedEventsTest.whatTheBoardRepeatsBeforeTheInputIsDiscardedWithoutTheOperation`.
- **Limite**: o sinal que chega antes de o workflow receber a entrada sai com `operação=null`. O `run=` vem do próprio Temporal.

### 11. Linha por mensagem da `run-inbox`

- **Linha nova**: `INFO Inbox message handled messageId= eventId= type= <o que ficou>` (`W/adapters/in/queue/InboxPoller.java:288`), a forma do `board-consumer`. A rota devolve o que ficou (`InboxRoute.java:25`), escrito por `HandledMessage`:

| Mensagem                        | O que fica na linha                                    |
| ------------------------------- | ------------------------------------------------------ |
| Início                          | `lifecycle=`                                           |
| Cancelar, pausar, retomar       | `delivered=true` ou `false`                            |
| Decisão, sinal, resolução       | `delivered=true`, ou `delivered=false reason=<código>` |
| Resposta de marco, vaga vencida | `delivered= milestone=`                                |
| Migração                        | `planId= run= stage=`                                  |
| Análise de migração             | `analysisId= status= runs=`                            |
| Sinal externo entregue          | O do sinal, com `integrationId=`                       |

- A rota que já escreve a própria linha devolve `OWN_LINE` (`InboxRoute.java:20`), e o poller não escreve outra: mensagem enviada, pedida e publicada, sinal lançado e publicado, workspace excluído, sinal externo recusado e a migração que falhou e segue pelo reconciliador.
- **Testes**: `InboxPollerObservabilityTest.leavesOneLinePerMessageWithWhatItLeftAndItsKeys` e `.writesNoSecondLineForTheRouteThatHasItsOwn`, `InboxRoutesForRunTest.saysWhyTheEngineRefusedWithoutThePhraseOfWhoDecided`, `MigrationRoutesTest.analysisRouteSaysHowTheAnalysisEnded` e as rotas em `InboxRoutesTest` e `ExternalSignalRequestedRouteTest`.

### 12. O `code` da recusa

- **Feito na lib**: `R/RefusedRequests.java:28` é um filtro de resposta que põe o código em `mdc.code` (`:31`) e chama a porta `RefusalCounter`, quando existe um bean dela (`:34`). O corpo diz o código por `CodedReply`; o `ErrorResponse` já implementa (`R/ErrorResponse.java:12`). O começo de cada pedido limpa a chave (`R/RequestIds.java:43`).
- **Linha**: a mesma `request_completed`, agora com `mdc.code` no pedido recusado.
- **Medida nova**: `RequestRefusals`, valor 1, com `code`, `status` e `route` (modelo da rota). Ligada no `run` (`config/UseCases.java:69`) e no `integration` (`config/UseCases.java:72`), que também ganhou o bloco EMF que não tinha.
- **Testes**: `RefusedRequestsTest` (5 casos), `RequestIdsTest.dropsTheRefusalOfThePreviousRequest` e `TracingTest.writesTheCodeOfTheRefusalInTheRequestLineAndInTheMeasure` no `run` e no `integration`.

### 13. SDK da AWS no trace

- **Feito**: `quarkus.<serviço>.telemetry.enabled=true` em cinco aplicações: `run` (dynamodb), `run-worker` (dynamodb, secretsmanager), `run-consumer` (dynamodb, eventbridge), `integration` (dynamodb, secretsmanager, cognito-user-pools) e `integration-consumer` (dynamodb, secretsmanager, sqs, eventbridge).
- **Sinal novo**: um span por chamada, com o nome do serviço e da operação, como `DynamoDb.Query`. O Collector descarta os atributos fora da lista dele; o nome fica.
- **Teste**: `SdkTelemetryTest.tracesTheCallsToTheTableAndToTheBus`, no `run-consumer`, o único cujo classpath de teste tem a instrumentação. Nas outras quatro, `%test` a deixa desligada, e nada a prova.

### 14. O que não tinha trace

- `run-consumer`: um `process stream` por execução do leitor (`StreamHandler.java:49`).
- `integration-consumer`: `process stream` (`StreamHandler.java:53`) e `process delivery-sweep` (`DeliverySweepHandler.java:50`), por `FunctionSpans.java:24`.
- `run-worker`: `process run-reconciler`, `process run-migration-reconciler` e `process run-message-expiry`, por `W/adapters/in/engine/ScheduledRound.java:29`, dentro da atividade da rodada.
- São raízes sem link, e a falha marca o status e o `error.type`.
- **Testes**: `StreamHandlerTracingTest`, `FunctionTracingTest` e `EngineSpansTest.eachRoundOfAScheduleStartsItsOwnTrace` e `.theRoundThatStoppedIsMarkedWithTheTypeOfTheFailure`.
- **Fica de fora**: a `sweep` da outbox (`SweepHandler.java`, da outra sessão).

### 15. A duração do workflow no trace

- **Feito**: `W/adapters/in/engine/RunSpan.java`, um span `run completed`, `run failed` ou `run cancelled`, do início ao fim da execução (`:40` e `:44`), sem atributo, com erro só no `failed`. Sai das atividades que gravam o encerramento (`EngineActivities.java:121` e `:133`).
- **Testes**: `EngineSpansTest.theFinishedRunLeavesASpanWithItsWholeDurationInItsTrace`, `.theFailedRunIsMarkedAsAnErrorAndTheCancelledOneIsNot` e `.theRunThatGoesOnLeavesNoSpan`.
- **Limites**: a atividade repetida depois de gravar emite o span de novo; a execução que encerra fora do workflow (cancelada antes de começar, migrada, corrigida pelo reconciliador) não o emite.

### 18. Chaves novas no `LogContext`

- **Feito**: `taskId`, `boardId`, `processId`, `incidentId`, `childRunId`, `partnerId` e `connectionId` (`O/LogContext.java:50` e `:52`). Só entram no mapa com valor (`:120`). O `during` passa a devolver as chaves que estavam na thread (`:165`), e o `adding` soma chaves às que estão lá (`:179`).
- **Testes**: seis casos novos em `LogContextTest`.

### 19. Dimensão da aplicação

- **Feito**: cada medida sai em dois conjuntos de dimensões, `[Service]` e `[Service, Application]` (`O/MetricLines.java:171`).
- **Teste**: `MetricLinesTest.separatesTheApplicationsOfAServiceInASecondSetOfDimensions`.

## O que a outra sessão precisa fazer

| Lacuna | O que muda nos serviços dela                                                                                                                                                                                                                                                                                                                                                                                       |
| ------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 5      | Nada no `process`: o cabeçalho é o `X-Request-Id`, que a `rest-errors` já lê (até 64 letras, números, pontos, hífens ou sublinhados; fora disso, gera outro). O valor é o `correlationId` da operação, o mesmo `requestId` do pedido de origem                                                                                                                                                                     |
| 12     | **Sozinho**: `mdc.code` na `request_completed` do `access`, `board`, `process` e `task`. **Por ligar**: a medida, com o bean de `RefusalCounter` (copiar do `config/UseCases.java:66` do `run`) e, no `access` e no `process`, o bloco EMF. **Por corrigir**: `GuardedColumnResponse` (`board`) e `InvalidGraphResponse` (`process`) implementarem `CodedReply`; até lá, a recusa delas sai sem código e sem conta |
| 13     | `quarkus.<serviço>.telemetry.enabled=true` para cada cliente da AWS da aplicação. Onde o lock não traz a instrumentação no classpath de teste, também `%test.quarkus.<serviço>.telemetry.enabled=false`                                                                                                                                                                                                            |
| 14     | Os leitores que só registram e as funções por minuto do `board`, do `task` e do `access`, e a `sweep`, no padrão do `StreamHandler` do `run-consumer`                                                                                                                                                                                                                                                              |
| 18     | Nada para compilar. `taskId`, `boardId` e as demais entram sozinhas nas rotas com esse parâmetro e nas mensagens com esse campo. Ajustar o `WriteDisputeLinesTest.java:97`                                                                                                                                                                                                                                         |
| 19     | Nada. As consultas do painel **Execução** buscam o nome da medida e o `service_name`, e a `Application` já era propriedade da linha. Para separar por aplicação no Loki: `` \|= `"Application":"run-worker"` ``                                                                                                                                                                                                    |

## Decisões

1. **18, chave sem valor.** Opções: (a) entrar vazia, como `cardId` e `runId`; (b) só com valor. **(b)**, exigida pelo pedido: o mapa de quem não cita o recurso fica igual.
2. **18, `during`.** Opções: (a) deixar a thread sem chaves no fim, como era; (b) devolver as que estavam. **(b)**: a sugestão 1 do retorno da outra sessão, e o `WriteDisputeLines` dela já fazia isso à mão. O `adding` é um método novo porque a linha de incidente soma uma chave às do workflow, em vez de trocá-las.
3. **19, conjuntos de dimensões.** Opções: (a) trocar por `[Service, Application]`; (b) os dois; (c) construtor opcional. **(b)**: a (a) apaga a soma por serviço, e a (c) deixaria cada serviço decidir. Custo: uma série a mais por medida e aplicação na CloudWatch.
4. **5 e 7, como a correlação chega.** Opções: (a) ler do `mdc` no adaptador; (b) passar pela porta. **(b)**: a chamada roda em outra thread, onde o `mdc` não chega. Muda mais assinaturas, e o compilador cobra quem esquecer.
5. **5, atividade.** Opções: (a) campo novo na entrada; (b) `ContextPropagator` ou cabeçalho do Temporal. **(a)**: a (b) grava no histórico. O replay compara só o id e o tipo da atividade (`WorkflowStateMachines.validateCommand`, `temporal-sdk` 1.42.0), e os campos faltam como `null` no histórico antigo.
6. **6, onde pôr as chaves.** Opções: (a) `operação=` em cada texto; (b) `ContextPropagator`; (c) interceptor do worker. **(c)**: a (a) depende de cada linha nova lembrar e não alcança a do SDK, e a (b) grava no histórico.
7. **8 e 9, onde escrever.** Opções: (a) no `InterpreterWorkflow`; (b) em `Incidents` e `ExchangedEvents`. **(b)**: o workflow está no limite de 20 dependências do mesmo pacote. Não ganhou nenhuma.
8. **9, medida.** Opções: (a) uma medida comum com o tipo na propriedade; (b) uma por tipo. **(b)**, como as vizinhas `SignalDiscarded` e `MessageDiscarded`.
9. **11, quem escreve a linha.** Opções: (a) cada rota; (b) o poller, com o que a rota devolve. **(b)**: só ele tem o `messageId` do SQS, e a rota nova não consegue esquecer. É a forma que a outra sessão usou.
10. **11, a execução na linha de migração.** A resposta do `board` cita a execução em `fromRunId`, que não é chave do log; por isso a linha leva `run=` no texto.
11. **12, onde o código aparece.** Opções: (a) mudar o formato da `request_completed`; (b) `mdc.code`. **(b)**: a (a) quebraria o `RequestCorrelationTest` do `task`, que confere o texto exato.
12. **12, como contar.** Opções: (a) a `rest-errors` depender da `outbox`; (b) repetir o EMF nela; (c) uma porta que o serviço liga. **(c)**: a (a) muda os locks do `process`, e a (b) duplica o formato.
13. **13, como ligar.** Opções: (a) `AwsSdkTelemetry` à mão no cliente; (b) a propriedade da extensão. **(b)**: a instrumentação já está nos locks de produção como dependência condicional do Quarkus, sem dependência nova.
14. **13, SQS do `run-worker`.** Fica desligado: ele recebe e apaga mensagens fora do span da entrega, e o interceptor ainda pediria o `AWSTraceHeader` em cada recebimento.
15. **14, o que abre span.** Opções: (a) um por execução ou rodada; (b) um por registro lido; (c) só a rodada que muda algo. **(a)**: a (b) multiplica spans de quem só registra, e a (c) esconde a rodada lenta ou que falhou.
16. **14, alcance.** O leitor e a `delivery-sweep` do `integration-consumer` entraram junto, porque o serviço é desta sessão, embora a lacuna citasse o `run`.
17. **15, a duração.** Opções:
    - (a) um span emitido pela atividade do encerramento, com início e fim explícitos;
    - (b) o `RunWorkflow` do interceptor oficial, que repete a cada replay, o motivo do ADR 0056;
    - (c) uma medida, que não põe a duração no trace.

    **(a)**, a que o pedido recomenda. O `setStartTimestamp(Instant)` e o `end(Instant)` foram conferidos com `javap` na `opentelemetry-api` 1.62.0.

## Documentação

- **Guia** `observabilidade-de-recurso-novo.md`: saíram da lista, sem renumerar as outras, as lacunas 5, 6, 7, 8, 9, 15 (a duração do workflow), 18 e 19 da `main`. Ficaram reduzidas ao que resta as da linha por mensagem (`task-consumer`), do `code` (medida nos serviços da outra sessão, dois corpos próprios e o BFF), do SDK da AWS (serviços da outra sessão e Go) e do que não tem trace (`board`, `task`, `access` e a `sweep`). Corpo, tabelas, checklists e consultas acertados.
- **`observabilidade-local.md`**: spans novos, a consulta da duração, as chamadas à AWS e a busca por código de recusa.
- **ADRs**: 0052 (código na linha, SDK da AWS), 0055 (função que não trata mensagem, limites) e 0056 (duração, agendas como raiz, interceptor das chaves, custos). O 0051 não afirma nada que tenha mudado e não foi tocado.
- **READMEs**: `outbox`, `rest-errors`, `tracing`, `run`, `run/worker`, `run/consumer`, `integration` e `integration/consumer`; e o `AGENTS.md` do `run`.
- **Fora da minha lista, por acertar**: `docs/guides/desempenho-e-recursos.md:153` cita só a dimensão `Service`.

## Não conferido

- Compilação, formatação, testes e o replay dos históricos gravados.
- Os spans e as linhas na pilha local: nada foi visto no Tempo nem no Loki, e nenhuma consulta dos guias foi executada.
- Se o contexto do trace acompanha as chamadas assíncronas do SDK da AWS nas APIs, para o span cair dentro do da rota.
- Volume novo de traces. Pelos intervalos padrão, as três agendas somam cerca de 7.500 rodadas por dia (15 s em `MigrationSettings`, 1 min e 5 min no `application.properties:66` e `:60`), e a `delivery-sweep`, 1.440.
- As checagens `node tools/ai/check-*.mjs`, que ficam com quem orquestra (o `AGENTS.md` do `run` mudou).

## Bloqueios

Nenhum.

## Desvios do pedido

- Uma vez, no começo, um comando só de leitura usou `cd` para uma subpasta.
- Baixei do Maven Central, para a pasta temporária da sessão, fontes públicas do `temporal-sdk`, `temporal-opentracing`, `temporal-test-server`, `quarkus-amazon-common` e `opentelemetry-aws-sdk-2.2`, só para leitura.

## Arquivos por projeto e por lacuna

Vários arquivos servem a mais de uma lacuna; onde isso acontece, o commit por lacuna precisa separar por trecho ou juntar as lacunas citadas.

- **`packages/outbox`**: `LogContext` e `LogContextTest` (18); `MetricLines` (19, com as constantes da 9 e da 12) e `MetricLinesTest` (19); `README.md`.
- **`packages/rest-errors`** (12): novos `CodedReply`, `RefusalCounter`, `RefusedRequests`, `RequestRefusal` e `RefusedRequestsTest`; alterados `ErrorResponse`, `RequestIds`, `RequestRoutes`, `RequestIdsTest` e `README.md`.
- **`packages/tracing`** (12, só fixtures): `RequestLines`, novo `MeasureLines` e `README.md`.
- **`apps/backend/run/core`**:
  - 7: `ExecutionEngine`, `Cancellations`, `ForwardIntervention`, `ConfirmMilestone`, `ReportCapacityExpiry` e `FakeExecutionEngine`;
  - 5: `ProcessVersions`, `MigrationTargets`, `MigrationReanalysis`, `AnalyzeMigrationPlan`, `RecordRunStart`, `RecordChildRun`, `InMemoryProcessVersions` e os testes `AnalyzeMigrationPlanTest`, `MigrationBatchEndToEndTest` e `RecordRunStartTest`;
  - 5 e 7: `MigrationConductor` e `MigrationConductorTest`.
- **`apps/backend/run/worker`**:
  - 5: `ProcessClient`, `ProcessApi`, `ProcessMigrationTargets`, `ProcessMigrationReanalysis`, `MigrationVersions`, `RunActivityCalls` e os testes `FakeProcess`, `ProcessApiTest`, `FlociMachineTokenTest`, `ProcessMigrationReanalysisPagingTest`, `FakePlatform`, `config/TracingTest`, `EngineActivitiesTest`, `InterpreterWorkflowTest` e `InterpreterWorkflowActivitiesTest`;
  - 5 e 6: `VersionRequest` e `ConnectionRequest`;
  - 6: novos `CorrelatedInput`, `CorrelatedLines` e `CorrelatedLinesTest`; `TemporalConnection`, `ChildRecord`, `EngineResult`, `MessageRejection`, `Projection`, `Rejection`, `ResolutionRejection`, `RetainedLookup`, `RunInput`, `SignalRejection`, `ClosedRunsCheckTest`, `WorkflowRig`, `WorkflowTracingReplayTest` e `WorkflowTracingTest`;
  - 6 e 14: `ClosedRunsCheck`;
  - 7: `TemporalExecutionEngine`, `TemporalExecutionEngineTest` e `MigratedRunIntegrationTest`;
  - 8: `Incidents` e `InterpreterWorkflowChildrenTest`;
  - 8 e 9: `InterpreterWorkflow` e `InterpreterWorkflowIncidentsTest`;
  - 9: `ExchangedEvents`, `WorkflowMeasures` e `ExchangedEventsTest`;
  - 11: novo `HandledMessage`; `InboxPoller`, `InboxRoute`, as rotas de `adapters/in/queue` e os testes `InboxPollerTest`, `InboxPollerTracingTest`, `InboxPollerObservabilityTest`, `InboxRoutesTest`, `InboxRoutesForRunTest`, `ExternalSignalRequestedRouteTest`, `MigrationRoutesTest` e `FlociRecoveryTest` (a `RunAnalysisRequestedRoute` e o `MigrationRoutesTest` servem também à 5);
  - 13: `application.properties`;
  - 14: novo `ScheduledRound`; `MigrationReconcileCheck`, `MessageExpiryCheck` e `TraceSampling`;
  - 15: novo `RunSpan`; 5 e 15: `EngineActivities`; 14 e 15: novo `EngineSpansTest`;
  - `README.md`.
- **`apps/backend/run`**: `UseCases` e `TracingTest` (12), `application.properties` (13), `README.md` e `AGENTS.md`.
- **`apps/backend/run/consumer`**: `StreamHandler` e novo `StreamHandlerTracingTest` (14), `application.properties` e novo `SdkTelemetryTest` (13), `README.md`.
- **`apps/backend/integration`**: `UseCases` e `TracingTest` (12), `application.properties` (12 e 13), `README.md`.
- **`apps/backend/integration/consumer`**: novos `FunctionSpans` e `FunctionTracingTest`, `StreamHandler` e `DeliverySweepHandler` (14), `application.properties` (13), `README.md`.
- **`docs`**: `guides/observabilidade-de-recurso-novo.md`, `guides/observabilidade-local.md`, ADRs 0052, 0055 e 0056.

Não mudei nada em `packages/run-persistence` nem em `packages/integration-persistence`. As alterações da worktree em `apps/backend/process`, `packages/process-*` e `apps/frontend` não são minhas.

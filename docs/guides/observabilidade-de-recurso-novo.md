# Guia: observabilidade de recurso novo

O que a base de observabilidade já registra sozinha e o que um recurso novo precisa escrever, por tipo de mudança, com o exemplo a copiar. Quem planeja usa a seção [Checklist por tipo de mudança](#checklist-por-tipo-de-mudança); quem implementa copia o vizinho citado, com o teste dele.

As decisões estão nos ADRs [0051](../adr/0051-pilha-local-de-observabilidade.md) (pilha local), [0052](../adr/0052-traces-http-com-opentelemetry-nos-servicos.md) (traces HTTP), [0055](../adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md) (traces nas mensagens) e [0056](../adr/0056-traces-no-temporal.md) (traces no Temporal). Como subir e consultar a pilha está no guia da [observabilidade local](./observabilidade-local.md). Os princípios de log e o que não pode ir para ele estão na rule `error-handling` da raiz.

Cada citação traz o arquivo, a linha e o trecho, conferidos em 24/12/2026. Se a linha mudou, procure pelo trecho.

## Resumo

**A base pega sozinha:**

- o pedido HTTP, do BFF ao serviço: a linha `request_completed`, o `requestId`, o trace e as medidas por rota (volume, erro e latência);
- o erro inesperado de uma rota, uma vez, com o `requestId` da resposta;
- o caminho da mensagem gravada pela outbox: o `traceparent` no item, a publicação, a varredura, o span e a linha do publicador;
- toda mensagem que chega à `run-inbox`: as chaves de correlação, a idade do fato, o span com link e a falha;
- no Temporal, os spans de início, sinal, update, atividade e execução filha;
- a tentativa de cada atividade automática em Go: a linha com o resultado e, no conector ligado com `measured`, a duração e a falha;
- o fato de domínio do `run`: a linha do tempo, o registro de mudanças e a outbox, na mesma transação.

**Pede código:**

- a linha que diz o que o recurso decidiu: a recusa, o que foi ignorado, a alternativa e a repetição. Os núcleos não logam;
- a medida de negócio: nome novo, no `MetricLines` ou no `metrics.go`;
- todo consumidor de fila em Lambda, que não tem lote comum;
- o esquema da mensagem em `packages/contracts`: sem ele, e sem o serviço declarar o tipo, o span sai com o nome `unknown`;
- o texto do fato na linha do tempo do painel;
- os blocos de configuração que os geradores não põem (a seção [Configuração de uma aplicação nova](#configuração-de-uma-aplicação-nova));
- painel de medida de negócio: só o **Execução**, das medidas de erros, escalações e sinais do `run-worker`; alarme não existe nenhum, e a seção [Lacunas da base](#lacunas-da-base) diz por quê.

## A pilha e o caminho de cada sinal

| Sinal             | De onde sai                                                      | Por onde passa no ambiente local                                                       | Onde se vê                                                  |
| ----------------- | ---------------------------------------------------------------- | -------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| Log               | JSON no stdout de cada processo                                  | Grupo do CloudWatch no Floci, lido pelo Collector a cada 10 s, limpo e enviado ao Loki | Grafana, dashboard **Logs** e **Explore** com o Loki        |
| Trace             | SDK do OpenTelemetry, por OTLP sobre HTTP                        | Collector (descarta ruído, limpa, aplica a lista de atributos) e Tempo                 | Grafana, **Explore** com o Tempo                            |
| Medida por rota   | Nenhum serviço a escreve: o Collector conta os spans de servidor | Conector `span_metrics` do Collector e Prometheus                                      | Dashboards **Serviços** e **Serviço**                       |
| Medida de negócio | Linha EMF (formato de métrica embutida da CloudWatch) no stdout  | O mesmo caminho do log: no Floci ela fica só no log                                    | Busca pela linha no Loki ou no CloudWatch; nenhum dashboard |

Os pontos que decidem o que aparece:

- **Ligar o trace.** O endereço do Collector vem do SSM, [main.tf:123](../../infra/terraform/envs/local/observability/main.tf#L123) (`"observability/otlp/endpoint" = module.observability.otlp_endpoint`), e é lido no deploy. Sem ele, o SDK de Java nasce desligado ([TracingSwitch.java:29](../../packages/tracing/src/main/java/dev/processplatform/tracing/TracingSwitch.java#L29) (`boolean disabled = isBlank(context.getValue(ENDPOINT));`)) e o BFF não monta nada ([tracing.go:48](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L48) (`if endpoint == "" {`)).
- **Grupos de log.** O Collector lê os prefixos de [variables.tf:127](../../infra/terraform/modules/observability-stack/variables.tf#L127) (`lambda          = "/aws/lambda/"`), do BFF, do `run-worker` e do `activity-worker`. Função nova entra sozinha; serviço novo no ECS, não.
- **Rótulos do Loki.** Só o serviço, tirado do nome do grupo ([collector.yaml:125](../../infra/terraform/modules/observability-stack/config/collector.yaml#L125) (`"^/aws/lambda/(.+?)-(?:local|dev|homolog|prod)-.*$"`)), e o nível ([collector.yaml:157](../../infra/terraform/modules/observability-stack/config/collector.yaml#L157) (`keys: [level]`)). O resto se busca dentro da linha.
- **Atributos do span.** Só chegam ao Tempo os da lista fechada do Collector ([collector.yaml:58](../../infra/terraform/modules/observability-stack/config/collector.yaml#L58) (`allow_all_keys: false`)). Dos atributos escritos à mão nos serviços, só o `error.type` está em uso, e ele está na lista ([collector.yaml:74](../../infra/terraform/modules/observability-stack/config/collector.yaml#L74) (`- error.type`)).
- **Medidas por rota.** Contam só o span de servidor ([collector.yaml:93](../../infra/terraform/modules/observability-stack/config/collector.yaml#L93) (`- span.kind != SPAN_KIND_SERVER`)). Span de mensagem, de atividade ou de workflow não vira medida.
- **Ruído.** Saúde e a rota `changes`, que o BFF repete no tempo real, são descartadas ([collector.yaml:21](../../infra/terraform/modules/observability-stack/config/collector.yaml#L21) (`filter/noise:`)).
- **Limpeza do log.** O valor de `code` ou `state` só passa com minúsculas e sublinhado ([collector.yaml:143](../../infra/terraform/modules/observability-stack/config/collector.yaml#L143) (`(?i:\\b(?:code|state)`)); qualquer outro sai como `[redacted]` no Loki.

### O que está previsto para a AWS

Não existe conta AWS. O que os ADRs já dizem:

- alarmes e observabilidade esperam o gatilho "serviço em produção" ([0011-estrutura-profissional-do-terraform.md:37](../../docs/adr/0011-estrutura-profissional-do-terraform.md#L37) (`| Serviço em produção   | Alarmes e observabilidade`)), e a pilha local é a única exceção ([0051-pilha-local-de-observabilidade.md:12](../../docs/adr/0051-pilha-local-de-observabilidade.md#L12) (`Alarmes, retenção longa e AWS real seguem no gatilho do ADR 0011`));
- na Lambda, a descarga dos spans por invocação precisa ser decidida antes do primeiro deploy, porque a função congela depois da resposta ([0052-traces-http-com-opentelemetry-nos-servicos.md:29](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md#L29) (`a descarga por invocação precisa ser decidida antes do primeiro deploy`));
- a Lambda precisaria de `VpcConfig` para achar o Collector pelo Cloud Map ([0051-pilha-local-de-observabilidade.md:36](../../docs/adr/0051-pilha-local-de-observabilidade.md#L36) (``uma Lambda precisaria de `VpcConfig` para resolver o nome (não testado)``));
- a CloudWatch extrai as métricas das linhas EMF, o que o Floci não faz ([desempenho-e-recursos.md:153](../../docs/guides/desempenho-e-recursos.md#L153) (`Na AWS, a CloudWatch extrai as métricas dessas linhas`)).

## Inventário do que existe

### Logs

| Aplicação                        | Formato                                                                    | Contexto que vem do logger                                                                                                                                                |
| -------------------------------- | -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| APIs Java                        | JSON do Quarkus: `time`, `level` em maiúsculas, `message` e o objeto `mdc` | `mdc.requestId` em todas; `mdc.traceId` e `mdc.spanId` com o trace ligado; `workspaceId`, `cardId`, `runId` e `operationId` no `access`, no `board`, no `run` e no `task` |
| Consumidores Java e `run-worker` | O mesmo                                                                    | `workspaceId`, `operationId`, `cardId`, `runId` e `activationId`, quando a mensagem os traz                                                                               |
| `backoffice-bff`                 | JSON do `slog`: `time`, `level` em minúsculas, `message`                   | `requestId`, `traceId` e `spanId`                                                                                                                                         |
| `activity-worker`                | O mesmo do BFF                                                             | `traceId` e `spanId`; na atividade, `activity`, `effectKey`, `attempt`, `workspaceId`, `runId` e `activationId`                                                           |

- **`requestId`.** A lib `rest-errors` o põe no MDC antes da autenticação ([RequestIds.java:42](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/RequestIds.java#L42) (`MDC.put(MDC_KEY, id);`)). O BFF o põe no `context` ([runtime.go:165](../../apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go#L165) (`next.ServeHTTP(w, r.WithContext(withRequestID(r.Context(), id)))`)) e o repassa a cada serviço ([forward_request_id.go:18](../../apps/backend/backoffice-bff/cmd/backoffice-bff/forward_request_id.go#L18) (`forwarded.Header.Set(requestIDHeader, id)`)). Entre serviços Java, quem repassa é o cliente REST com [ProcessClient.java:25](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/out/rest/ProcessClient.java#L25) (`@RegisterClientHeaders`).
- **`operationId`.** É o `requestId` na rota ([LogContext.java:92](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L92) (`fields.put(OPERATION_ID, requestId);`)) e o `correlationId` do envelope na mensagem ([LogContext.java:74](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L74) (`fields.put(OPERATION_ID, correlationId);`)). É o mesmo valor: a busca pelo `requestId` no dashboard **Logs** acha a cadeia, do pedido até o início do workflow.
- **Chaves de correlação.** A lista é fechada ([LogContext.java:37](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L37) (`static final List<String> KEYS = List.of(WORKSPACE_ID, CARD_ID, RUN_ID,`)): chave fora dela é descartada em silêncio. Na rota, os nomes são os dos parâmetros do caminho ([LogContext.java:89](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L89) (`for (String key : List.of(WORKSPACE_ID, CARD_ID, RUN_ID)) {`)).
- **Outra thread.** As chaves não acompanham a continuação de um cliente assíncrono. Quem loga o resultado reabre o contexto com [LogContext.java:131](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L131) (`public static void during(Map<String, String> fields, Runnable work) {`).
- **Redação em Go.** O campo fora de `safeKeys` sai como `[redacted]` ([runtime.go:103](../../apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go#L103) (`return slog.String(attr.Key, redacted)`) no BFF, [runtime.go:252](../../apps/backend/activity-worker/cmd/activity-worker/runtime.go#L252) (`return slog.String(attr.Key, redacted)`) no `activity-worker`).
- **Workflow.** O logger é o do SDK, que cala no replay ([InterpreterWorkflow.java:317](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L317) (`private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);`)). As chaves do `LogContext` não chegam ao workflow: a linha leva `run={}` no texto.

Os níveis, pelo que os vizinhos fazem:

| Nível   | Quando                                                               | Exemplo                                                                                                                                                                                                                                              |
| ------- | -------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ERROR` | Inesperado, ou o que não vai se resolver tentando de novo            | [CommonErrorMapper.java:45](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java#L45) (`LOG.errorf(failure, "request_failed requestId=%s", requestId);`)                                                  |
| `WARN`  | Recusa, falha que será repetida, dependência fora do ar, alternativa | [ExternalSignalRequestedRoute.java:57](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java#L57) (`LOG.warnf("Sinal externo recusado sem repetir: motivo=%s execução=%s"`) |
| `INFO`  | O resultado de uma unidade de trabalho e o que não mudou nada        | [CommandsHandler.java:131](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L131) (`LOG.infof("Inbox message handled messageId=%s eventId=%s type=%s"`)                     |
| `DEBUG` | Passo a passo e a saúde                                              | [LoggedChanges.java:21](../../apps/backend/run/consumer/src/main/java/dev/processplatform/run/consumer/adapters/in/stream/LoggedChanges.java#L21) (`LOG.debugf("Stream record received sequenceNumber=%s eventName=%s",`)                            |

O ALB grava os access logs num bucket à parte, com expiração ([0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:24](../../docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md#L24) (`- **Access logs do ALB**`)); eles não chegam ao Loki.

O erro de domínio esperado de uma rota não vai para o log, por decisão ([SKILL.md:104](../../apps/backend/.agents/skills/skill-error-handling/SKILL.md#L104) (``- `domain`: erro esperado, sem log``)): dele fica o status na `request_completed`.

### Medidas de negócio (EMF)

Todas no namespace `ProcessPlatform`, com a dimensão `Service`, que em Java é o nome da aplicação até o primeiro hífen ([MetricLines.java:129](../../packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java#L129) (`return application.substring(0, hyphen);`)). As propriedades ficam na linha e não viram dimensão.

| Medida                                                                                 | Unidade | Além de `Service` | Propriedades                                                                         | Onde é escrita                                                                                                                                                                                                                                                                    |
| -------------------------------------------------------------------------------------- | ------- | ----------------- | ------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `CardMoveLatency`                                                                      | ms      |                   | `status`                                                                             | [MoveLatency.java:41](../../apps/backend/board/src/main/java/dev/processplatform/board/adapters/in/rest/MoveLatency.java#L41) (`metrics.milliseconds(MetricLines.CARD_MOVE_LATENCY, incoming.elapsed(),`)                                                                         |
| `MilestoneToCardDelay`                                                                 | ms      |                   | `messageType`                                                                        | [CommandsHandler.java:136](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L136) (`measureAge(message, MetricLines.MILESTONE_TO_CARD_DELAY);`)                                                          |
| `MessageAge`                                                                           | ms      |                   | `messageType`                                                                        | [CommandsHandler.java:108](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L108) (`measureAge(received, MetricLines.MESSAGE_AGE);`)                                                                     |
| `OutboxPending`                                                                        | número  |                   |                                                                                      | [SweepHandler.java:82](../../packages/outbox/src/main/java/dev/processplatform/outbox/SweepHandler.java#L82) (`metrics.count(MetricLines.OUTBOX_PENDING, report.found(), Map.of());`)                                                                                             |
| `HumanWaitTime`                                                                        | ms      |                   | `stepKind`                                                                           | [DynamoTasks.java:241](../../packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoTasks.java#L241) (`MetricLines.HUMAN_WAIT_TIME,`)                                                                                                                 |
| `RunTransitions`                                                                       | número  |                   | `cause`                                                                              | [DynamoRuns.java:166](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/DynamoRuns.java#L166) (`metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`)                                                                                       |
| `ConnectorCallDuration`                                                                | ms      | `Connector`       | `activity`, `workspaceId`, `runId`, `activationId` e `outcome`                       | [connector_metrics.go:63](../../apps/backend/activity-worker/cmd/activity-worker/connector_metrics.go#L63) (`{name: metricCallDuration, unit: unitMilliseconds, value: elapsed.Milliseconds()},`)                                                                                 |
| `ConnectorFailures`                                                                    | número  | `Connector`       | As mesmas                                                                            | [connector_metrics.go:64](../../apps/backend/activity-worker/cmd/activity-worker/connector_metrics.go#L64) (`{name: metricCallFailures, unit: unitCount, value: failures},`)                                                                                                      |
| `RealtimeConnectionsOpened`                                                            | número  |                   | `requestId` e `workspaceId`                                                          | [realtime_metrics.go:55](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L55) (`{name: metricConnectionsOpened, unit: unitCount, value: 1},`)                                                                                                            |
| `RealtimeOpenConnections`                                                              | número  |                   | As mesmas e, no fim, `reason`                                                        | [realtime_metrics.go:56](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L56) (`{name: metricOpenConnections, unit: unitCount, value: m.open.Add(1)},`)                                                                                                  |
| `RealtimeConnectionDuration`                                                           | ms      |                   | `requestId`, `workspaceId` e `reason`                                                | [realtime_metrics.go:66](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L66) (`{name: metricConnectionDuration, unit: unitMilliseconds,`)                                                                                                               |
| `RealtimeOwnerQueries`                                                                 | número  |                   | As mesmas                                                                            | [realtime_metrics.go:67](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L67) (`{name: metricOwnerQueries, unit: unitCount, value: c.queries.Load()},`)                                                                                                  |
| `RealtimeEventsSent`                                                                   | número  |                   | As mesmas                                                                            | [realtime_metrics.go:68](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L68) (`{name: metricEventsSent, unit: unitCount, value: int64(events)},`)                                                                                                       |
| `ErrorThrown`, `ErrorCaught`, `ErrorPropagated`, `ErrorUnhandled`                      | número  |                   | `errorCode`; `origin` no lançamento                                                  | [EventMeasures.java:68](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventMeasures.java#L68) (`Measure.of(MetricLines.ERROR_THROWN)`), depois de gravar o fato                                                                                |
| `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved`, `EscalationPropagated` | número  |                   | `escalationCode`; `origin` no lançamento e na sem captura; `interrupting` na captura | [EventMeasures.java:81](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventMeasures.java#L81) (`Measure.of(MetricLines.ESCALATION_THROWN)`), depois de gravar o fato                                                                           |
| `SignalThrown`, `SignalCaught`                                                         | número  |                   | `signalName`; `interrupting` na captura                                              | [EventMeasures.java:96](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventMeasures.java#L96) (`Measure.of(MetricLines.SIGNAL_THROWN)`), depois de gravar o fato                                                                               |
| `SignalBroadcastReach`                                                                 | número  |                   | `workspaceId`, `origin`, `signalName`, `subscribed`                                  | [SignalReach.java:29](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/SignalReach.java#L29) (`metrics.count(MetricLines.SIGNAL_BROADCAST_REACH, reach.received().size(),`), a cada difusão; o valor é quantas execuções receberam    |
| `SignalDiscarded`, `EscalationDiscarded`                                               | número  |                   | `signalName` ou `escalationCode`, e `reason`                                         | [WorkflowMeasures.java:40](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowMeasures.java#L40) (`count(MetricLines.SIGNAL_DISCARDED, "signalName", signalName, reason);`), junto da linha do descarte, sem repetir no replay |
| `WriteDisputes`                                                                        | número  |                   | `attempts` e `gaveUp`                                                                | [WriteDisputeLines.java:50](../../packages/outbox/src/main/java/dev/processplatform/outbox/WriteDisputeLines.java#L50) (`metrics.count(MetricLines.WRITE_DISPUTES, 1, Map.of("attempts",`), uma por gravação disputada que se repetiu, no `board` e no `task`                     |

A `MessageAge` sai também no `task-consumer` ([CommandsHandler.java:148](../../apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/queue/CommandsHandler.java#L148) (`MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),`)) e no `run-worker` ([InboxPoller.java:283](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L283) (`MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),`)). O `ConnectorFailures` sai com 0 no sucesso e 1 na falha ([connector_metrics.go:29](../../apps/backend/activity-worker/cmd/activity-worker/connector_metrics.go#L29) (`WHY: o ConnectorFailures sai com 0 no sucesso e 1 na falha`)): a média é a taxa de falha.

### Traces

| O que é instrumentado             | Nome do span                                          | Mecanismo                                                                                                                                                                                                                                                           |
| --------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| HTTP de entrada nas APIs Java     | Método e modelo da rota                               | Extensão do Quarkus trazida pela lib `tracing`: [build.gradle:14](../../packages/tracing/build.gradle#L14) (`api 'io.quarkus:quarkus-opentelemetry'`)                                                                                                               |
| HTTP de saída entre serviços Java | Método                                                | A mesma extensão, no cliente REST: [TracingTest.java:78](../../apps/backend/run/src/test/java/dev/processplatform/run/adapters/in/rest/TracingTest.java#L78) (`SpanData client = recorded.await(traceId, SpanKind.CLIENT);`)                                        |
| HTTP de entrada no BFF            | Método e modelo da rota                               | [tracing.go:96](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L96) (`return otelhttp.NewHandler(next, serviceName,`)                                                                                                                              |
| HTTP de saída do BFF aos serviços | Método                                                | [tracing.go:115](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L115) (`traced.Transport = otelhttp.NewTransport(client.Transport,`)                                                                                                               |
| Publicação da outbox              | `publish <tipo>`                                      | Lib `outbox`: [PublisherHandler.java:84](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L84) (`MessageSpan span = publisher.spanOf(item);`)                                                                                   |
| Consumo de stream e de fila       | `process <tipo>`                                      | Lib `outbox`: [MessageSpan.java:51](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L51) (`return open("process " + listed(type, messages), SpanKind.CONSUMER,`)                                                                    |
| Entrega de webhook                | `process webhook delivery`                            | Lib `outbox`: [MessageSpan.java:56](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L56) (`return open("process webhook delivery", SpanKind.CONSUMER, origin);`)                                                                    |
| Varredura da outbox               | `process sweep`                                       | Lib `outbox`: [SweepHandler.java:70](../../packages/outbox/src/main/java/dev/processplatform/outbox/SweepHandler.java#L70) (`try (MessageSpan span = MessageSpan.process(FUNCTION, Optional.empty(),`)                                                              |
| Outra função por minuto           | `process <função>`                                    | No `board`: [FunctionSpans.java:26](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/FunctionSpans.java#L26) (`return MessageSpan.process(function, Optional.empty(), FUNCTIONS);`)                            |
| Leitor que só registra            | `process stream`                                      | No `task`: [StreamHandler.java:49](../../apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer/adapters/in/stream/StreamHandler.java#L49) (`try (MessageSpan span = MessageSpan.process(FUNCTION, Optional.empty(),`)                          |
| Temporal, no `run-worker`         | A operação e o nome, como `StartWorkflow:RunWorkflow` | Interceptors oficiais, no cliente e no worker: [TemporalConnection.java:64](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalConnection.java#L64) (`.setInterceptors(tracing.clientInterceptors()).build();`) |
| Temporal, no `activity-worker`    | O da atividade                                        | Interceptor oficial: [tracing.go:83](../../apps/backend/activity-worker/cmd/activity-worker/tracing.go#L83) (`return []interceptor.WorkerInterceptor{tracingInterceptor}, nil`)                                                                                     |

- **Link, e não pai.** Cada publicador e consumidor abre um trace próprio, ligado por link ao de quem gravou o fato ([MessageSpan.java:100](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L100) (`.setNoParent();`) e [MessageSpan.java:101](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L101) (`origin.flatMap(TraceParent::spanContextOf).ifPresent(builder::addLink);`)). A execução que nenhum fato causa (a função por minuto e o leitor que só registra) abre o trace dela sem link.
- **`traceparent`.** Entra no item da outbox só com o span amostrado ([TraceParent.java:43](../../packages/outbox/src/main/java/dev/processplatform/outbox/TraceParent.java#L43) (`if (!span.isValid() || !span.isSampled()) {`)), e o publicador o repassa como está ([OutboxPublisher.java:92](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxPublisher.java#L92) (`.ifPresent(value -> message.get().put(TraceParent.FIELD, value));`)).
- **Raiz do trace.** No BFF, só o pedido atendido começa um trace ([tracing.go:82](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L82) (`if parameters.Kind == trace.SpanKindServer {`)). No `run-worker`, só o consumo de uma mensagem ([TraceSampling.java:30](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/config/TraceSampling.java#L30) (`return spanKind == SpanKind.CONSUMER`)). O `activity-worker` nunca começa ([tracing.go:64](../../apps/backend/activity-worker/cmd/activity-worker/tracing.go#L64) (`sdktrace.WithSampler(sdktrace.ParentBased(sdktrace.NeverSample())),`)).
- **Operações do Temporal.** Aparecem o início, o sinal, o update, a atividade agendada, a atividade executada, a execução filha e o sinal entre workflows. Ficam de fora a entrada do workflow, do sinal e do update, que o replay repetiria ([WorkflowTracing.java:32](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/WorkflowTracing.java#L32) (`private static final Set<SpanOperationType> REPLAYED = EnumSet.of(`)).
- **Sem dado no span.** O span do Temporal leva só nome, pai e resultado ([AnonymousTracerProvider.java:17](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/AnonymousTracerProvider.java#L17) (`Spans que só levam nome, pai e resultado`)). O de mensagem leva o status e o `error.type` ([MessageSpan.java:79](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L79) (`span.setAttribute(ERROR_TYPE, errorType);`)).
- **Sem span por decisão.** Saúde, retorno do login e canal de tempo real no BFF ([tracing.go:31](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L31) (`var untracedPaths = map[string]bool{`)), e o workflow, que só repassa o contexto ([0056-traces-no-temporal.md:16](../../docs/adr/0056-traces-no-temporal.md#L16) (`**Workflow sem span**`)).
- **SDK da AWS.** Não é instrumentado, em Java nem em Go: DynamoDB, SQS, S3, EventBridge e Secrets Manager não aparecem no trace.

### Painéis e alertas

Os painéis do Grafana estão em JSON no módulo `observability-stack`, provisionados na partida:

- **Logs** ([grafana-dashboard-logs.json:43](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-logs.json#L43) (`"title": "Tudo de um requestId",`) e [grafana-dashboard-logs.json:74](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-logs.json#L74) (`"title": "Erros do serviço",`), que filtra só o nível `ERROR`);
- **Serviços** ([grafana-dashboard-services.json:18](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-services.json#L18) (`"title": "Resumo do período",`)): pedidos, erros 5xx e p95 de cada serviço;
- **Serviço** ([grafana-dashboard-service.json:47](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-service.json#L47) (`"title": "Rotas no período",`)): por rota, volume, 4xx, 5xx, p50, p95 e p99;
- **Pilha** ([grafana-dashboard-stack.json:18](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-stack.json#L18) (`"title": "Componentes",`)): a saúde da própria pilha;
- **Execução** ([grafana-dashboard-runs.json:18](../../infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json#L18) (`"title": "Total no período",`)): as medidas de erros, escalações e sinais do `run-worker`, o alcance de cada difusão de sinal e os descartes por motivo, contadas das linhas de medida que o Loki guarda.

Não existe alarme nem alerta versionado, no Terraform, no `serverless.yml` ou no Grafana.

### Painel e BFF

- **Painel (navegador).** Não envia log, erro, medida nem trace, e não manda `X-Request-Id`: os cabeçalhos são só os de [http-client.ts:105](../../apps/frontend/backoffice/src/shared/api/http-client.ts#L105) (`function toHeaders(request: HttpRequest): Record<string, string> {`). O `requestId` do corpo de erro não é lido ([problem.ts:75](../../apps/frontend/backoffice/src/shared/api/problem.ts#L75) (`type: optionalText(body.code) ?? UNTYPED_PROBLEM,`)). A tela de erro inesperado mostra o `digest` do Next ([error-screen.tsx:36](../../apps/frontend/backoffice/src/app/error-screen.tsx#L36) (``detail={digest ? `Código do erro: ${digest}` : undefined}``)).
- **BFF.** É o primeiro registro da ação da pessoa: uma `request_completed` por pedido ([router.go:78](../../apps/backend/backoffice-bff/cmd/backoffice-bff/router.go#L78) (`slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`)), com o `workspaceId`, o `cardId` e o `runId` do caminho, e o `X-Request-Id` em toda resposta ([runtime.go:164](../../apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go#L164) (`w.Header().Set(requestIDHeader, id)`)).

## Checklist por tipo de mudança

O quadro resume; cada tipo tem a seção com o mecanismo e o exemplo.

| Tipo de mudança                   | Vem sozinho                                                              | Tem de ser escrito                                                                |
| --------------------------------- | ------------------------------------------------------------------------ | --------------------------------------------------------------------------------- |
| Rota HTTP num serviço Java        | `request_completed`, `requestId`, trace, medidas por rota, erro 500      | Nomes dos parâmetros do caminho, repasse do id no cliente novo, medida de negócio |
| Caso de uso ou comando no núcleo  | Nada no núcleo; o contexto de trace de quem chama                        | Resultado devolvido como valor e logado no adaptador                              |
| Fato de domínio                   | Linha do tempo, outbox, registro de mudanças, correlação e `traceparent` | Tipo, corpo, texto no painel e, se fecha um intervalo, a medida                   |
| Evento no barramento ou mensagem  | Publicação, repetição, span e linha do publicador, recusa pelo esquema   | Esquema, exemplos e destino no Terraform                                          |
| Consumidor                        | No stream e na `run-inbox`, tudo; na fila em Lambda, nada                | `tracedType` ou rota; na fila em Lambda, o handler inteiro                        |
| Workflow, atividade, sinal, timer | Spans do Temporal, log de falha da atividade                             | Linha do que foi ignorado ou recusado, fato do que mudou, história de replay      |
| Efeito do interpretador           | O que vale para o fato, depois que ele existe                            | Cada elo entre o workflow e o fato, e a linha quando o efeito é uma parada        |
| Atividade automática em Go        | Linha por tentativa, trace, incidente pelo tipo do erro                  | `measured` no conector, código de erro, chave de log nova                         |
| Rota no BFF                       | `request_completed`, trace, repasse do id, falha do repasse              | A rota na lista, com os nomes de parâmetro certos                                 |
| Tela ou ação no painel            | O pedido, a partir do BFF                                                | Texto do fato, texto do erro e estado de falha da tela                            |
| Recurso de infraestrutura         | Grupo de log da Lambda e do ECS; DLQ da fila                             | Prefixo do log no Collector, variável do trace, runbook da DLQ                    |
| Incidente ou intervenção          | Fatos e lista de incidentes                                              | A linha `WARN` e o código do motivo                                               |
| Erro novo                         | Status na `request_completed` e nas medidas; `requestId` no corpo        | Código, status, texto no painel e, se é dependência, a linha                      |

### Rota HTTP nova num serviço Java

**Vem sozinho**

- Uma linha `request_completed` com método, modelo da rota, status e duração. Mecanismo: o log de acesso do Quarkus, ligado pela lib `rest-errors` ([microprofile-config.properties:6](../../packages/rest-errors/src/main/resources/META-INF/microprofile-config.properties#L6) (`quarkus.http.access-log.pattern=request_completed method=%m route=%{d,route} status=%s durationMs=%D`)), com a rota posta por um filtro de resposta ([RequestRoutes.java:26](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/RequestRoutes.java#L26) (`@ServerResponseFilter`)).
- O `requestId`, aceito do BFF ou gerado. Mecanismo: filtro do Vert.x registrado antes da autenticação ([RequestIds.java:36](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/RequestIds.java#L36) (`filters.register(RequestIds::assign, BEFORE_AUTHENTICATION);`)).
- O erro inesperado, uma vez, em `ERROR`, com a resposta 500 genérica. Mecanismo: mapper da lib ([CommonErrorMapper.java:45](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java#L45) (`LOG.errorf(failure, "request_failed requestId=%s", requestId);`)).
- O span com o nome da rota, dentro do trace do BFF. Mecanismo: extensão do OpenTelemetry; prova em [TracingTest.java:77](../../apps/backend/run/src/test/java/dev/processplatform/run/adapters/in/rest/TracingTest.java#L77) (`assertEquals("GET /v1/workspaces/{workspaceId}/runs", server.getName());`).
- Volume, 4xx, 5xx e p95 da rota nos dashboards. Mecanismo: o conector do Collector, pelo span de servidor ([collector.yaml:171](../../infra/terraform/modules/observability-stack/config/collector.yaml#L171) (`- name: http.route`)).
- No `access`, no `board`, no `process`, no `run` e no `task`, as chaves de correlação. Mecanismo: filtro de pedido do serviço ([RequestCapture.java:30](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RequestCapture.java#L30) (`LogContext.fill(LogContext.ofRoute(`)).

**Tem de ser escrito**

- Os parâmetros do caminho com os nomes `workspaceId`, `cardId` e `runId` ([LogContext.java:89](../../packages/outbox/src/main/java/dev/processplatform/outbox/LogContext.java#L89) (`for (String key : List.of(WORKSPACE_ID, CARD_ID, RUN_ID)) {`)): outro nome não vira chave.
- No `integration`, o filtro das chaves não existe: copie o [RequestCapture.java:30](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RequestCapture.java#L30) (`LogContext.fill(LogContext.ofRoute(`) e o que as tira na resposta ([RequestCapture.java:36](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/RequestCapture.java#L36) (`LogContext.clear();`)).
- Cliente REST novo para outro serviço: `@RegisterClientHeaders`, como em [ProcessClient.java:25](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/out/rest/ProcessClient.java#L25) (`@RegisterClientHeaders`).
- Rota chamada de fora da plataforma: o caminho em [application.properties:25](../../apps/backend/integration/src/main/resources/application.properties#L25) (`processplatform.tracing.untrusted-paths=${quarkus.oidc.ingest.tenant-paths}`). Cliente para terceiro: [VertxWebhookSender.java:69](../../apps/backend/integration/consumer/src/main/java/dev/processplatform/integration/consumer/adapters/out/http/VertxWebhookSender.java#L69) (`.setTracingPolicy(TracingPolicy.IGNORE);`).
- Medida de negócio, quando a duração da rota não basta: copie o filtro [MoveLatency.java:41](../../apps/backend/board/src/main/java/dev/processplatform/board/adapters/in/rest/MoveLatency.java#L41) (`metrics.milliseconds(MetricLines.CARD_MOVE_LATENCY, incoming.elapsed(),`) e o teste dele, que recebe as linhas numa lista ([MoveLatencyTest.java:28](../../apps/backend/board/src/test/java/dev/processplatform/board/adapters/in/rest/MoveLatencyTest.java#L28) (`new MetricLines("board", Clock.systemUTC(), lines::add`)).

### Caso de uso ou comando novo no núcleo

**Vem sozinho**

- O contexto de trace: o caso de uso roda dentro do span da rota, da mensagem ou da atividade que o chamou. Mecanismo: [0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md:15](../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md#L15) (`` o provedor de propagação do `quarkus-opentelemetry` ``).
- Mais nada. Nenhum núcleo tem logger, e a regra é não importar OpenTelemetry ([AGENTS.md:28](../../apps/backend/AGENTS.md#L28) (`Nenhum núcleo importa OpenTelemetry`)).

**Tem de ser escrito**

- O resultado como valor (um veredito, uma contagem, um relatório), e a linha no adaptador que chama:
  - veredito com a recusa: [ExternalSignalRequestedRoute.java:56](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java#L56) (`if (verdict instanceof ExternalSignalVerdict.Refused(var reason)) {`);
  - contagem do que foi feito: [WorkspaceDeletedRoute.java:45](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/WorkspaceDeletedRoute.java#L45) (`() -> LOG.infof("Execuções do workspace excluído canceladas:"`);
  - relatório de uma rodada, com `WARN` quando sobra trabalho: [ReconcilerHandler.java:78](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/ReconcilerHandler.java#L78) (`LOG.warnf("Capacity wait reconciliation hit its limit; the next run"`).
- Em Go, o que o núcleo decide sem falhar sai pela porta [ports.go:124](../../apps/backend/activity-worker/internal/core/ports.go#L124) (`type Monitor interface {`), e o entrypoint loga ([activities.go:152](../../apps/backend/activity-worker/cmd/activity-worker/activities.go#L152) (`loggerFrom(ctx, m.logger).WarnContext(ctx, "activity_step_failed", "step", step, "error", err)`)).
- A falha tolerada de uma dependência, onde ela é tratada: [S3AttachmentFiles.java:68](../../apps/backend/board/src/main/java/dev/processplatform/board/adapters/out/persistence/S3AttachmentFiles.java#L68) (`.invoke(failure -> LOG.warnf(failure,`).
- A gravação que pessoas e mensagens disputam: no `board`, [WriteAttempts.java:36](../../apps/backend/board/core/src/main/java/dev/processplatform/board/core/application/service/WriteAttempts.java#L36) (`static <T> Uni<T> retrying(WriteDisputes disputes, WriteSubject subject,`) e, no `task`, [TaskWrites.java:35](../../apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/TaskWrites.java#L35) (`static <T> Uni<T> retrying(WriteDisputes disputes, WriteSubject subject,`), com o `WriteSubject` do que ela muda. A linha, com as tentativas e se desistiu, e a medida `WriteDisputes` saem do registro comum: [WriteDisputeLines.java:57](../../packages/outbox/src/main/java/dev/processplatform/outbox/WriteDisputeLines.java#L57) (`LOG.logf(level, "Write disputed by another request attempts=%d gaveUp=%s%s",`). A repetição que nasce num adaptador o chama direto: [DynamoTaskFiles.java:91](../../packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoTaskFiles.java#L91) (`.invoke((added, failure) -> disputes.ended(idsOf(file.location()),`).
- O teste da linha, com as chaves: [CapturedLog.java:37](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/CapturedLog.java#L37) (`public void assertCorrelated(String start, String workspace,`), usado em [ExternalSignalRequestedRouteTest.java:126](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRouteTest.java#L126) (`log.assertCorrelated("Sinal externo recusado", "ws-1",`).

### Fato de domínio novo

O exemplo é o do `run`; `board` e `task` seguem a mesma forma, com a lib de persistência deles.

**Vem sozinho**

- O item da outbox e o registro da linha do tempo, na transação do agregado. Mecanismo: a lib de persistência percorre os fatos da mudança ([CommandRecords.java:119](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/CommandRecords.java#L119) (`OutboxItem.of(workspace, facts.get(position),`) e [CommandRecords.java:126](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/CommandRecords.java#L126) (`TimelineItem.of(workspace, written.run(), facts.get(position),`)).
- A correlação com o pedido ([OutboxItem.java:85](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxItem.java#L85) (`item.put(CORRELATION_ID, text(event.correlationId()));`)) e o `traceparent` ([OutboxItem.java:95](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxItem.java#L95) (`TraceParent.current().ifPresent(`)).
- O registro de mudanças, que faz o painel atualizar em tempo real ([OutboxItem.java:97](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxItem.java#L97) (`ChangeLog.write(item, workspaceId, event, recordedAt, change);`)).

**Tem de ser escrito**

- O tipo, no passado e com versão ([RunFact.java:266](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunFact.java#L266) (`return "run.child-started.v1";`)), e o corpo ([EventBodies.java:152](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventBodies.java#L152) (`case ChildStarted started -> run(started)`)).
- O texto na linha do tempo do painel ([timeline-text.ts:281](../../apps/frontend/backoffice/src/shared/process/timeline-text.ts#L281) (`'run.child-started.v1': childStartedText,`)). Sem ele, a tela mostra o nome do tipo ([timeline-text.ts:301](../../apps/frontend/backoffice/src/shared/process/timeline-text.ts#L301) (`return text === undefined ? entry.type : text(entry);`)).
- A entrada do registro de mudanças, quando o fato muda um recurso que a tela acompanha ([OutboxItem.java:104](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/OutboxItem.java#L104) (`static ChangeLog.Entry changeOf(ProcessRun run) {`)).
- A medida, se o fato fecha um intervalo ou uma contagem que alguém acompanha: copie [DynamoRuns.java:166](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/DynamoRuns.java#L166) (`metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),`) e [DynamoRunsMetricTest.java:46](../../packages/run-persistence/src/test/java/dev/processplatform/run/persistence/DynamoRunsMetricTest.java#L46) (`void countsTheRevisionsOfTheRunWhenItCloses() throws Exception {`).
- A decisão de publicar. Só sai do serviço o tipo com esquema ou da lista de comandos internos ([Messages.java:29](../../packages/outbox/src/main/java/dev/processplatform/outbox/Messages.java#L29) (`return commands.contains(type) || ContractSchemas.exists(type);`)); os outros ficam na outbox até o TTL.

O fato já é o registro durável: não escreva também uma linha de log para dizer que ele foi gravado.

### Evento no barramento ou mensagem nova em fila

O caminho inteiro está em [Mensagem nova na outbox e no barramento](#mensagem-nova-na-outbox-e-no-barramento).

**Vem sozinho**, para o tipo que passa pela outbox

- O `traceparent` no envelope, o span `publish <tipo>` com link, a linha do lote e a repetição pela varredura. Mecanismo: a lib `outbox`, no publicador ([OutboxPublisher.java:92](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxPublisher.java#L92) (`.ifPresent(value -> message.get().put(TraceParent.FIELD, value));`) e [PublisherHandler.java:84](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L84) (`MessageSpan span = publisher.spanOf(item);`)) e na varredura ([SweepHandler.java:79](../../packages/outbox/src/main/java/dev/processplatform/outbox/SweepHandler.java#L79) (`OutboxSweep.Report report = sweep.run().await().atMost(RUN_TIMEOUT);`)).

**Tem de ser escrito**

- O esquema com o envelope e o campo opcional ([run.external-signal-requested.v1.json:70](../../packages/contracts/schemas/run.external-signal-requested.v1.json#L70) (`"traceparent": {`)), com os exemplos válidos e inválidos, um deles com contexto ([with-traceparent.json:12](../../packages/contracts/examples/card.moved.v1/valid/with-traceparent.json#L12) (`"traceparent": "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-03",`)).
- O destino no barramento ([main.tf:254](../../infra/terraform/envs/local/data/main.tf#L254) (`"run.external-signal-requested.v1"     = ["run"]`)).
- Mensagem que vai direto para uma fila, sem outbox: o `traceparent` à mão no corpo ([DeliveryMessages.java:42](../../apps/backend/integration/consumer/src/main/java/dev/processplatform/integration/consumer/adapters/out/queue/DeliveryMessages.java#L42) (`TraceParent.current().ifPresent(`)) e a leitura dele ([DeliveryMessages.java:50](../../apps/backend/integration/consumer/src/main/java/dev/processplatform/integration/consumer/adapters/out/queue/DeliveryMessages.java#L50) (`return TraceParent.of(JSON.readTree(body));`)).

### Consumidor novo

**Vem sozinho**

- **Stream do DynamoDB**, com o `StreamBatch` da lib: as chaves no MDC, o span com link, o `WARN` da falha com o registro de onde o lote retoma e a linha do lote ([StreamBatch.java:69](../../packages/outbox/src/main/java/dev/processplatform/outbox/StreamBatch.java#L69) (`LogContext scope = LogContext`), [StreamBatch.java:88](../../packages/outbox/src/main/java/dev/processplatform/outbox/StreamBatch.java#L88) (`LOG.warnf(failure,`) e [StreamBatch.java:51](../../packages/outbox/src/main/java/dev/processplatform/outbox/StreamBatch.java#L51) (`LOG.infof("Stream batch handled records=%d failedAt=%s", records.size(),`)).
- **Rota nova na `run-inbox`**: tudo o que está em [Sinal que nasce de uma rota de fila](#sinal-que-nasce-de-uma-rota-de-fila). Mecanismo: o `InboxPoller`, por onde toda mensagem passa ([InboxPoller.java:218](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L218) (`private Uni<Delivery> handle(String queueUrl, Message message) {`)).
- **Fila em Lambda**: nada. Não existe lote comum de SQS na lib.

**Tem de ser escrito**

- No stream, os tipos tratados em `tracedType`; o padrão é não abrir span ([StreamChanges.java:21](../../packages/outbox/src/main/java/dev/processplatform/outbox/StreamChanges.java#L21) (`return Optional.empty();`)). Exemplo: [OutboxFacts.java:98](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/OutboxFacts.java#L98) (`return change.text("type").filter(READ::contains);`). O tipo sem esquema só dá nome ao span quando o serviço o declara: [TracedFacts.java:31](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/TracedFacts.java#L31) (`.withSchemasAndCommands(OutboxFacts.READ);`).
- Na fila em Lambda, copie o `CommandsHandler` do `board`, que tem todas as partes:
  - o span: [CommandsHandler.java:90](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L90) (`try (MessageSpan span = MessageSpan.process(`);
  - as chaves: [CommandsHandler.java:106](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L106) (`try (LogContext scope = LogContext.open(LogContext.ofMessage(`);
  - a idade do fato: [CommandsHandler.java:108](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L108) (`measureAge(received, MetricLines.MESSAGE_AGE);`);
  - o resultado: [CommandsHandler.java:131](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L131) (`LOG.infof("Inbox message handled messageId=%s eventId=%s type=%s"`);
  - a falha, no span e no log: [CommandsHandler.java:140](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L140) (`span.failed(failure);`) e [CommandsHandler.java:141](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L141) (`LOG.warnf(failure, "Inbox message failed; SQS delivers it again"`);
  - a linha do lote: [CommandsHandler.java:83](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandler.java#L83) (`LOG.infof("Inbox batch handled messages=%d failed=%d", messages,`).
- Os testes vizinhos: [MessageTracingTest.java:128](../../apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/MessageTracingTest.java#L128) (`void marksOnlyTheMessageThatFailedAndLinksEachToItsOrigin()`) e [CommandsHandlerObservabilityTest.java:105](../../apps/backend/board/consumer/src/test/java/dev/processplatform/board/consumer/adapters/in/queue/CommandsHandlerObservabilityTest.java#L105) (`void appliesTheMessageWithItsCorrelationKeysInTheMdc() throws IOException {`).
- Função por minuto: o span da execução ([ReconcilerHandler.java:52](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/ReconcilerHandler.java#L52) (`try (MessageSpan span = FunctionSpans.open(FunctionSpans.RECONCILER)) {`)), a linha do relatório ([ReconcilerHandler.java:85](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/ReconcilerHandler.java#L85) (`LOG.infof("Capacity waits reconciled found=%d admitted=%d settled=%d"`)) e o `WARN` quando para no meio ([ReconcilerHandler.java:70](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/ReconcilerHandler.java#L70) (`LOG.warnf(failure, "Capacity wait reconciliation stopped; the next run"`)).

### Workflow, atividade, sinal, timer e execução filha no Temporal

**Vem sozinho**

- Os spans, pelos interceptors registrados no cliente e no worker ([TemporalConnection.java:64](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalConnection.java#L64) (`.setInterceptors(tracing.clientInterceptors()).build();`) e [TemporalConnection.java:78](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalConnection.java#L78) (`.setWorkerInterceptors(tracing.workerInterceptors()).build());`)):
  - início: `StartWorkflow:RunWorkflow`, filho da mensagem que pediu ([TracingTest.java:198](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/config/TracingTest.java#L198) (`.equals("StartWorkflow:RunWorkflow"))`));
  - sinal: [WorkflowTracingReplayTest.java:212](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L212) (`assertTrue(names.contains("SignalWorkflow:milestoneAnswered"),`);
  - update: [WorkflowTracingReplayTest.java:216](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L216) (`assertTrue(names.stream().anyMatch(n -> n.startsWith("UpdateWorkflow:")),`);
  - atividade: [WorkflowTracingReplayTest.java:218](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L218) (`assertTrue(names.stream().anyMatch(n -> n.startsWith("StartActivity:")),`) e [WorkflowTracingReplayTest.java:220](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L220) (`assertTrue(names.stream().anyMatch(n -> n.startsWith("RunActivity:")),`);
  - execução filha, no trace da mãe: [WorkflowTracingReplayTest.java:290](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L290) (`span -> span.getName().startsWith("StartChildWorkflow:")),`).
- A falha de uma atividade Java, em `WARN`, a cada tentativa. Mecanismo: o próprio SDK do Temporal, que loga `{} failure. ActivityId={}, activityType={}, attempt={}` (`ActivityTaskExecutors.java` do `temporal-sdk` 1.42.0). Importa porque a atividade do workflow repete sem limite ([RunActivityCalls.java:41](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java#L41) (`WHY: a atividade tenta de novo sem limite`)).
- As chaves `WorkflowId`, `WorkflowType` e `RunId` no `mdc` das linhas do workflow e da atividade. Mecanismo: o SDK (`WorkflowThreadImpl.java` e `ActivityWorker.java`). O `WorkflowId` é o `runId` da plataforma ([TemporalExecutionEngine.java:186](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalExecutionEngine.java#L186) (`.setWorkflowId(run.id().value())`)); o `RunId` do SDK é outro id, o da execução no Temporal.
- **Timer**: nada no trace nem no log. O que se vê é o fato que a projeção grava ([RunFact.java:472](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunFact.java#L472) (`return "run.timer-started.v1";`)).

**Tem de ser escrito**

- O fato do que mudou, pela atividade que grava a projeção do passo ([RunActivityCalls.java:89](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java#L89) (`activities.project(new Projection(input.workspaceId(), input.runId(),`)).
- A linha de tudo o que o workflow recusa, ignora ou recebe tarde, com `run={}` no texto, porque o `operationId` não está no `mdc`:
  - `WARN` quando alguém precisa olhar: [InterpreterWorkflow.java:860](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L860) (`log.warn("Prazo recusado pelo interpretador; a etapa fica sem prazo"`) e [InterpreterWorkflow.java:1667](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1667) (`log.warn("Resposta de marco sem espera; o processo não muda run={}"`);
  - `INFO` quando nada muda: [InterpreterWorkflow.java:2135](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L2135) (`log.info("Filha encerrada depois de a etapa sair; nada muda run={}"`).
- Sempre pelo `Workflow.getLogger`: outro logger repetiria a linha a cada replay.
- Nenhum span dentro do workflow ([AGENTS.md:7](../../apps/backend/run/AGENTS.md#L7) (`nada novo nele pode abrir um`)).
- A história gravada do caso novo, nas **duas** listas: a do replay ([RecordedHistoriesReplayTest.java:72](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/RecordedHistoriesReplayTest.java#L72) (`private static final List<String> HISTORIES = List.of("person-steps",`)) e a do replay com os interceptors de trace ([WorkflowTracingReplayTest.java:68](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L68) (`private static final List<String> HISTORIES = List.of("person-steps",`)), que prova que nenhum span se repete. São listas separadas, e esquecer a segunda não quebra teste nenhum.
- Agenda nova: a linha do registro ([MigrationReconcileSchedule.java:127](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/MigrationReconcileSchedule.java#L127) (`LOG.infof("Agenda %s do reconciliador %s: a cada %d s, uma rodada por vez"`)) e a do resultado da rodada ([ClosedRunsCheck.java:56](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/ClosedRunsCheck.java#L56) (`LOG.infof("Reconciliação conferiu %d execução(ões) encerrada(s) no motor"`) ou, só na falha, [MigrationReconcileCheck.java:36](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/MigrationReconcileCheck.java#L36) (`LOG.warnf("Reconciliação de migrações: %d registro(s) falharam de %d"`)). Agenda não gera trace.
- Atividade Java que chama outro serviço com token de máquina: o cliente dentro de [ProcessApi.java:51](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/rest/ProcessApi.java#L51) (`return CallerTrace.keeping(vertx,`), para o span não sair sem pai.

### Efeito novo do interpretador

O efeito sai do interpretador puro e vira fato no núcleo do `run`. Cada elo é escrito; o que vem depois do fato é o da seção [Fato de domínio novo](#fato-de-domínio-novo).

**Vem sozinho**

- O span `RunActivity:` da projeção. Mecanismo: o interceptor do worker ([WorkflowTracing.java:53](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/WorkflowTracing.java#L53) (`public WorkerInterceptor[] workerInterceptors() {`)).
- Depois do fato, a linha do tempo, a outbox, o registro de mudanças e o `traceparent`. Mecanismo: a lib de persistência ([CommandRecords.java:119](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/CommandRecords.java#L119) (`OutboxItem.of(workspace, facts.get(position),`)).

**Tem de ser escrito**, na ordem (o exemplo é a execução filha)

1. O efeito que viaja no histórico: [EffectView.java:46](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/EffectView.java#L46) (`@JsonSubTypes.Type(value = EffectView.ChildStarted.class,`).
2. Quem o emite no workflow: [InterpreterWorkflow.java:1901](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1901) (`return new EffectView.ChildStarted(activation, step.step(),`).
3. A tradução para o núcleo: [EffectTranslation.java:165](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/EffectTranslation.java#L165) (`case EffectView.ChildStarted(`).
4. O efeito no núcleo: [InterpreterEffect.java:216](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/InterpreterEffect.java#L216) (`record ChildStarted(ActivationId activation, String step, String stepName,`).
5. A aplicação na execução: [ProcessRun.java:328](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ProcessRun.java#L328) (`case ChildStarted started -> awaitChild(started, by);`).
6. O fato, o corpo e o texto, como na seção do fato.
7. A linha, quando o efeito para a etapa: [InterpreterWorkflow.java:2040](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L2040) (`log.warn("Atividade parou num incidente run={} ativação={} origem={}"`).

### Atividade automática nova no `activity-worker`

**Vem sozinho**

- Uma linha por tentativa, `activity_completed` ou `activity_failed`, com a atividade, a chave do efeito, a tentativa, o workspace, a execução e a ativação. Mecanismo: o registro percorre o catálogo e envolve cada versão ([activities.go:57](../../apps/backend/activity-worker/cmd/activity-worker/activities.go#L57) (`for _, ref := range a.refs {`), [activities.go:105](../../apps/backend/activity-worker/cmd/activity-worker/activities.go#L105) (`logger.InfoContext(ctx, "activity_completed", "durationMs", durationMs)`) e [activities.go:110](../../apps/backend/activity-worker/cmd/activity-worker/activities.go#L110) (`logger.WarnContext(ctx, "activity_failed", "durationMs", durationMs, "kind", activityErr.Kind,`)).
- O span da atividade no trace da execução. Mecanismo: interceptor do Temporal no worker ([engine.go:160](../../apps/backend/activity-worker/cmd/activity-worker/engine.go#L160) (`Interceptors:                       interceptors,`)); prova em [tracing_test.go:60](../../apps/backend/activity-worker/cmd/activity-worker/tracing_test.go#L60) (`func TestAtividadeContinuaOTraceQueORunWorkerGravouSemIdsNemMensagemDeErro(t *testing.T) {`).
- O incidente e o fato no `run`, pelo tipo do erro ([activities.go:20](../../apps/backend/activity-worker/cmd/activity-worker/activities.go#L20) (`errorTypeTransient = "ActivityTransient"`)).

**Tem de ser escrito**

- A entrada no catálogo ([http.request.v1.json:2](../../packages/contracts/activities/http.request.v1.json#L2) (`"name": "http.request",`)) e a ligação ao conector **com `measured`**, que é o que dá duração e falha ([engine.go:90](../../apps/backend/activity-worker/cmd/activity-worker/engine.go#L90) (`httpRequestV1: measured(core.ConnectionHTTP, httpConnector, metrics),`)). Tipo de conexão novo vira valor novo da dimensão `Connector`.
- O `code` da falha, em minúsculas e sublinhado, e a mensagem sem dado de quem chama. O valor do segredo não entra em log nenhum ([AGENTS.md:11](../../apps/backend/activity-worker/AGENTS.md#L11) (`nunca o valor do segredo nem a entrada inteira da atividade`)).
- Chave de log nova em [runtime.go:197](../../apps/backend/activity-worker/cmd/activity-worker/runtime.go#L197) (`var safeKeys = map[string]bool{`); fora dela, o valor sai `[redacted]`.
- O destino de terceiro sem instrumentação: só o cliente entre serviços usa [tracing.go:167](../../apps/backend/activity-worker/cmd/activity-worker/tracing.go#L167) (`func (t *tracing) serviceTransport() http.RoundTripper {`).
- Os testes vizinhos: [connector_metrics_test.go:150](../../apps/backend/activity-worker/cmd/activity-worker/connector_metrics_test.go#L150) (`func TestConnectorsMedemCadaConectorComOTipoDaConexao(t *testing.T) {`) e [activities_test.go:101](../../apps/backend/activity-worker/cmd/activity-worker/activities_test.go#L101) (``for _, snippet := range []string{`"activity_completed"`,``).

### Rota nova no BFF

**Vem sozinho**

- A `request_completed`, com o modelo da rota e os ids do caminho. Mecanismo: middleware que envolve o router ([router.go:35](../../apps/backend/backoffice-bff/cmd/backoffice-bff/router.go#L35) (`return assignRequestID(logRequest(recoverPanic(protection.Handler(otelhttp.RouteMiddleware(mux)))))`)).
- O span com o modelo da rota ([tracing.go:100](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L100) (`otelhttp.WithRouteTracking(),`)); prova em [tracing_test.go:115](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing_test.go#L115) (`func TestTracingNomeiaOSpanEALinhaDoPedidoPeloModeloDaRota(t *testing.T) {`).
- O repasse do trace e do `X-Request-Id` ao serviço. Mecanismo: o cliente comum dos serviços ([main.go:115](../../apps/backend/backoffice-bff/cmd/backoffice-bff/main.go#L115) (`return traces.client(forwardingRequestID(&http.Client{Timeout: timeout}))`)).
- A falha do repasse, em `ERROR`, com o evento do serviço ([relay_routes.go:75](../../apps/backend/backoffice-bff/cmd/backoffice-bff/relay_routes.go#L75) (`slog.ErrorContext(r.Context(), h.unavailable.logEvent, "method", r.Method, "route", routeOf(r), "error", err)`)).

**Tem de ser escrito**

- A rota na lista do serviço, com `{workspaceId}`, `{cardId}` e `{runId}`: são os nomes que o log procura ([router.go:87](../../apps/backend/backoffice-bff/cmd/backoffice-bff/router.go#L87) (`var correlationPathValues = []string{"workspaceId", "cardId", "runId"}`)). Exemplo: [run_routes.go:19](../../apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go#L19) (`"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/signals",`).
- Serviço novo atrás do BFF: o evento de indisponibilidade ([run_routes.go:50](../../apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go#L50) (`logEvent: "run_relay_failed",`)) e o cliente feito pelo `serviceClient`.
- Handler próprio, fora do repasse: a linha com `slog.InfoContext`, `WarnContext` ou `ErrorContext`, porque só as variantes com contexto levam o `requestId` ([auth.go:79](../../apps/backend/backoffice-bff/cmd/backoffice-bff/auth.go#L79) (`slog.WarnContext(r.Context(), "login_return_rejected", "error", err)`)). Chave nova entra em [runtime.go:58](../../apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go#L58) (`var safeKeys = map[string]bool{`).
- Rota que dura minutos ou leva segredo na query: em [tracing.go:31](../../apps/backend/backoffice-bff/cmd/backoffice-bff/tracing.go#L31) (`var untracedPaths = map[string]bool{`), com medida própria no lugar do span ([realtime_metrics.go:54](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics.go#L54) (`m.metrics.emit(nil, []metric{`)) e o teste [realtime_metrics_test.go:14](../../apps/backend/backoffice-bff/cmd/backoffice-bff/realtime_metrics_test.go#L14) (`func TestRealtimeStreamMedeAConexaoDaAberturaAoFim(t *testing.T) {`).

### Tela ou ação nova no painel

**Vem sozinho**

- O registro começa no BFF: o pedido da ação, com a rota, o status, a duração e o trace. Mecanismo: o middleware do router ([router.go:78](../../apps/backend/backoffice-bff/cmd/backoffice-bff/router.go#L78) (`slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`)). Do navegador não sai sinal nenhum.
- O `X-Request-Id` na resposta, que a aba de rede do navegador mostra e que se cola no dashboard **Logs** ([runtime.go:164](../../apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go#L164) (`w.Header().Set(requestIDHeader, id)`)).

**Tem de ser escrito**

- O texto de cada fato novo na linha do tempo ([timeline-text.ts:281](../../apps/frontend/backoffice/src/shared/process/timeline-text.ts#L281) (`'run.child-started.v1': childStartedText,`)), com o teste em `timeline-text.spec.ts`.
- O texto de cada `code` novo ([process-errors.ts:23](../../apps/frontend/backoffice/src/shared/api/process-errors.ts#L23) (`export const PROCESS_ERROR_MESSAGES: Readonly<`)).
- O estado de falha da tela ([states.tsx:33](../../apps/frontend/backoffice/src/shared/ui/states.tsx#L33) (`export function ErrorState({`)): quem opera vê que a ação foi recusada e por quê.
- O lugar em que quem opera acompanha o recurso (lista, linha do tempo, incidente). O log é para quem investiga, e não substitui a tela.

### Recurso novo de infraestrutura

**Vem sozinho**

- **Lambda**: o grupo de log com retenção ([serverless.yml:57](../../apps/backend/run/serverless.yml#L57) (`logRetentionInDays: ${self:custom.logRetentionInDays.${sls:stage}, 7}`)) e a leitura pelo Collector, pelo prefixo ([variables.tf:127](../../infra/terraform/modules/observability-stack/variables.tf#L127) (`lambda          = "/aws/lambda/"`)). O nome do serviço no Grafana sai do nome do grupo ([collector.yaml:125](../../infra/terraform/modules/observability-stack/config/collector.yaml#L125) (`"^/aws/lambda/(.+?)-(?:local|dev|homolog|prod)-.*$"`)).
- **Serviço no ECS**: o grupo `/ecs/<nome>` ([main.tf:101](../../infra/terraform/modules/service-ecs/main.tf#L101) (`name              = "/ecs/${var.name}"`)).
- **Fila**: a DLQ e o número de entregas ([main.tf:11](../../infra/terraform/modules/sqs-queue/main.tf#L11) (`resource "aws_sqs_queue" "dlq" {`) e [main.tf:30](../../infra/terraform/modules/sqs-queue/main.tf#L30) (`maxReceiveCount     = var.max_receive_count`)).
- **Tabela e bucket**: nada.

**Tem de ser escrito**

- **Lambda**: a variável do trace ([serverless.yml:66](../../apps/backend/run/serverless.yml#L66) (`OTEL_EXPORTER_OTLP_ENDPOINT: ${ssm:${self:custom.ssm}/observability/otlp/endpoint, ''}`)).
- **Serviço no ECS**: a variável opcional ([services.auto.tfvars:52](../../infra/terraform/envs/local/services/services.auto.tfvars#L52) (`OTEL_EXPORTER_OTLP_ENDPOINT = "observability/otlp/endpoint"`)) e o prefixo do grupo na lista do Collector ([variables.tf:129](../../infra/terraform/modules/observability-stack/variables.tf#L129) (`run_worker      = "/ecs/run-worker"`)), com o teste [observability_stack.tftest.hcl:181](../../infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl#L181) (`run "collector_reads_only_the_service_log_groups" {`).
- **Fila**: a URL e o ARN da DLQ no SSM ([main.tf:432](../../infra/terraform/envs/local/data/main.tf#L432) (`"run/inbox-dlq/url"                       = module.run_inbox.dlq_url`)) e a DLQ no [runbook de reprocessamento](../runbooks/reprocessar-dlq-e-falhas-de-lote.md). Mensagem na DLQ não avisa ninguém: quem a acha é a consulta do runbook.
- **Tabela e bucket**: a falha de acesso é logada pelo adaptador que a trata, como em [S3AttachmentFiles.java:69](../../apps/backend/board/src/main/java/dev/processplatform/board/adapters/out/persistence/S3AttachmentFiles.java#L69) (`"attachment_file_not_discarded bucket=%s key=%s", bucket, key))`).

### Incidente e intervenção

**Vem sozinho**

- Os fatos `run.incident-*` na linha do tempo, a lista de incidentes e o texto no painel, para a causa que já existe. Mecanismo: a projeção do `run` ([ProcessRun.java:325](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/ProcessRun.java#L325) (`case IncidentOpened opened -> openIncident(opened, by);`)) e o mapa de textos ([timeline-text.ts:274](../../apps/frontend/backoffice/src/shared/process/timeline-text.ts#L274) (`'run.incident-opened.v1': incidentOpenedText,`)).
- A intervenção da pessoa: a linha da rota, o fato do pedido na linha do tempo ([RunFact.java:600](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/RunFact.java#L600) (`return "run.pause-requested.v1";`)) e, na `run-inbox`, tudo o que o `InboxPoller` registra.

**Tem de ser escrito**

- A linha `WARN` com a execução, a ativação, a origem e o código. O incidente de erro sem captura a tem ([InterpreterWorkflow.java:1815](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1815) (`log.warn("Erro sem captura; a etapa para num incidente run={}"`)), e o de atividade também ([InterpreterWorkflow.java:2040](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L2040) (`log.warn("Atividade parou num incidente run={} ativação={} origem={}"`)); o de tarefa vencida ([InterpreterWorkflow.java:907](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L907) (`views.add(EffectViews.taskIncident(step, id));`)), o de vaga vencida e o de execução filha ([InterpreterWorkflow.java:2173](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L2173) (`project(List.of(closed, EffectViews.childIncident(child.step(), id)),`)) abrem sem linha de log.
- O código do motivo, estável ([ActivityFailures.java:41](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/ActivityFailures.java#L41) (`static final String UNKNOWN_ACTIVITY = "unknown_activity";`)), e a mensagem segura, que vai para a tela.
- A recusa da resolução: como fato, para quem pediu ver, no padrão de [RunActivityCalls.java:124](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java#L124) (`activities.rejectResolution(new ResolutionRejection(input.workspaceId(),`).

### Erro novo

**Vem sozinho**

- O status na `request_completed` ([microprofile-config.properties:6](../../packages/rest-errors/src/main/resources/META-INF/microprofile-config.properties#L6) (`quarkus.http.access-log.pattern=request_completed method=%m route=%{d,route} status=%s durationMs=%D`)) e nas medidas por rota, e o `requestId` no corpo ([ErrorReplies.java:21](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/ErrorReplies.java#L21) (`return json(status, ErrorResponse.of(code, message, requestId(headers)));`)).
- O inesperado: 500 genérico e uma linha em `ERROR` ([CommonErrorMapper.java:45](../../packages/rest-errors/src/main/java/dev/processplatform/rest/errors/CommonErrorMapper.java#L45) (`LOG.errorf(failure, "request_failed requestId=%s", requestId);`)).

**Tem de ser escrito**

- O `code` no núcleo e o status no mapper do serviço ([ErrorMapper.java:43](../../apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest/ErrorMapper.java#L43) (`case INVALID_INPUT -> BAD_REQUEST;`)), e o texto no painel.
- A linha, só quando a causa é uma dependência: `WARN` com a falha e os ids, onde ela é tratada ([ProcessPublishedVersions.java:62](../../apps/backend/board/src/main/java/dev/processplatform/board/adapters/out/rest/ProcessPublishedVersions.java#L62) (`LOG.warnf(failure,`)). A recusa de regra não é logada, então o `code` só aparece para quem chamou.
- O nível: `ERROR` é para o inesperado ([SKILL.md:174](../../apps/backend/.agents/skills/skill-error-handling/SKILL.md#L174) (``Sem log, ou `info` e `warn`; `error` é para o inesperado``)). O dashboard **Logs** só lista `ERROR`; o `WARN` se consulta no Explore.

### Configuração de uma aplicação nova

Os geradores não põem tudo. Confira, na aplicação nova:

| Parte                            | O que o gerador já traz                                                                                                                                                                                  | O que falta, e de onde copiar                                                                                                                                                                                                                                                                                                                                                                                  |
| -------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| API Java (`http`)                | Log JSON, a lib `tracing` e a variável do trace ([serverless.yml__tmpl__:40](../../tools/serverless/src/generators/service-java/files/http/serverless.yml__tmpl__#L40) (`OTEL_EXPORTER_OTLP_ENDPOINT:`)) | A lib `rest-errors` ([build.gradle:32](../../apps/backend/run/build.gradle#L32) (`implementation project(':rest-errors')`)), o `RequestCapture` e o bloco EMF                                                                                                                                                                                                                                                  |
| Gatilho Java (`dynamodb-stream`) | Log JSON e retenção                                                                                                                                                                                      | As libs `outbox` e `tracing`, a variável do trace ([serverless.yml:47](../../apps/backend/run/consumer/serverless.yml#L47) (`OTEL_EXPORTER_OTLP_ENDPOINT: ${ssm:${self:custom.ssm}/observability/otlp/endpoint, ''}`)) e o bloco EMF                                                                                                                                                                           |
| Worker Java                      | Log JSON                                                                                                                                                                                                 | A lib `tracing` ([build.gradle:45](../../apps/backend/run/worker/build.gradle#L45) (`implementation project(':tracing')`)), o bloco EMF e, em processo longo, o contexto raiz em volta do que não é entrega ([InboxPoller.java:219](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L219) (`try (MessageSpan untraced = MessageSpan.none()) {`)) |
| Serviço Go                       | Log JSON, `requestId` e `request_completed`                                                                                                                                                              | `tracing.go`, `metrics.go` e as chaves de `safeKeys`; não há lib Go, e o código se repete por serviço ([AGENTS.md:12](../../apps/backend/activity-worker/AGENTS.md#L12) (`não há lib Go no repositório`))                                                                                                                                                                                                      |

O **bloco EMF** é o que faz a medida sair como linha crua, sem o JSON do log. Sem ele, a CloudWatch não a lê. São as cinco linhas a partir de [application.properties:21](../../apps/backend/board/src/main/resources/application.properties#L21) (`quarkus.log.handler.console."emf".format=%s%n`), em toda aplicação que chama o `MetricLines`, inclusive por uma lib (a `sweep` da outbox, o `DynamoRuns` e o `DynamoTasks`).

## Três caminhos que enganam

São os caminhos em que parece que a base pega tudo, e não pega.

### Sinal de workflow para workflow

Quando uma execução filha avisa a mãe, ou a mãe manda pausar a filha ([ADR 0043](../adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). Exemplos: `childPaused`, da filha para a mãe ([InterpreterWorkflow.java:1247](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1247) (`if (!ExchangedEvents.delivered(() -> mother.childPaused(input.runId()))) {`)), e `pause` e `resume`, da mãe para as filhas ([InterpreterWorkflow.java:1259](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1259) (`if (!ExchangedEvents.delivered(() -> signal.accept(child.stub()))) {`)).

**A base registra sozinha**

- Um span `SignalExternalWorkflow:<sinal>`, do lado de quem manda, no mesmo trace das duas, porque a filha nasce no trace da mãe ([WorkflowTracingReplayTest.java:252](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L252) (`void theChildRunStaysInTheTraceOfTheRunThatCallsIt()`)). Mecanismo: o interceptor do worker, cujo método `signalExternalWorkflow` existe no `temporal-opentracing` 1.42.0. O nome não está entre os silenciados ([WorkflowTracing.java:32](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/WorkflowTracing.java#L32) (`private static final Set<SpanOperationType> REPLAYED = EnumSet.of(`)).
- Do lado de quem recebe, nada no trace: `HandleSignal` é silenciado, para o replay não o repetir ([WorkflowTracing.java:34](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/WorkflowTracing.java#L34) (`SpanOperationType.HANDLE_SIGNAL, SpanOperationType.HANDLE_UPDATE);`)).
- Nenhuma linha de log e nenhuma medida. O sinal não passa pela outbox nem pela `run-inbox`, então não há `eventId`, `MessageAge` nem DLQ. Ele fica no histórico do Temporal.

**Tem de ser escrito**

- O destino já fechado, que a chamada devolve como exceção: `INFO` com as duas execuções ([InterpreterWorkflow.java:1248](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1248) (`log.info("Mãe já encerrada; o aviso da pausa da filha fica sem destino"`) e [InterpreterWorkflow.java:1260](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1260) (`log.info("Filha já encerrada; o sinal fica sem destino run={}"`)).
- Em quem recebe, a linha do sinal que chega e não muda nada: a filha que já saiu, a repetição, a recusa do interpretador. O modelo é [InterpreterWorkflow.java:2135](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L2135) (`log.info("Filha encerrada depois de a etapa sair; nada muda run={}"`). O `childPaused` de uma filha que já não está aberta passa sem linha ([InterpreterWorkflow.java:1225](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1225) (`if (paused && isOpenChild(childRunId)) {`)): não copie essa parte.
- O fato do que o sinal causou, em cada uma das duas execuções, para a linha do tempo contar a história. Exemplo: a pausa vira `run.paused.v1` ([InterpreterWorkflow.java:1181](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L1181) (`calls.reportState(EngineResult.PAUSED);`)).
- A história do caso nas duas listas de replay, a comum e a dos traces ([WorkflowTracingReplayTest.java:68](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/engine/WorkflowTracingReplayTest.java#L68) (`private static final List<String> HISTORIES = List.of("person-steps",`)), e, se o sinal importa no trace, a asserção do span `SignalExternalWorkflow:`, que nenhum teste faz hoje.

### Sinal que nasce de uma rota de fila

Quando uma mensagem da `run-inbox` vira sinal ou update de uma execução. Exemplos: o sinal pedido pela tela ([SignalRequestedRoute.java:29](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/SignalRequestedRoute.java#L29) (`return "run.signal-requested.v1";`)) e o que vem de uma integração ([ExternalSignalRequestedRoute.java:33](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java#L33) (`return "run.external-signal-requested.v1";`)).

**A base registra sozinha**, pelo `InboxPoller`, por onde toda mensagem passa

- As chaves de correlação durante a entrega ([InboxPoller.java:246](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L246) (`.deferred(() -> LogContext.within(logFields,`)).
- A idade do fato, com o tipo ([InboxPoller.java:236](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L236) (`measureAge(parsed, message);`)).
- O span `process <tipo>`, com link para quem gravou o fato e o erro da falha ([InboxPoller.java:262](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L262) (`try (MessageSpan span = MessageSpan.process(parsed.type(), origin,`)); prova em [InboxPollerTracingTest.java:105](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/InboxPollerTracingTest.java#L105) (`void deliversInsideItsOwnSpanLinkedToTheOrigin() throws Exception {`).
- Dentro dele, o span do sinal ou do update. Mecanismo: o interceptor do cliente do Temporal ([WorkflowTracing.java:45](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/WorkflowTracing.java#L45) (`public WorkflowClientInterceptor[] clientInterceptors() {`)).
- A falha, com o tipo, o `eventId` e o número de recebimentos ([InboxPoller.java:320](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L320) (`LOG.warnf("Mensagem da run-inbox não concluída, volta pela visibilidade:"`)); a mensagem sem rota ([InboxPoller.java:239](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L239) (`LOG.warnf("Mensagem sem rota na run-inbox, deixada para a reentrega"`)) e a malformada ([InboxPoller.java:229](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L229) (`LOG.errorf("Mensagem malformada na run-inbox, deixada para a DLQ:"`)).
- A linha do lote, só com contagens ([InboxPoller.java:332](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L332) (`LOG.infof("Lote da run-inbox: recebidas=%d entregues=%d sem_rota=%d"`)). A mensagem entregue não tem linha própria.

**Tem de ser escrito**

- O resultado da entrega, na rota, com o contexto reaberto por `LogContext.during`, porque o caso de uso responde em outra thread:
  - a recusa que não se repete ([0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md:71](../../docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md#L71) (`A mensagem é reconhecida, sem repetir e sem ir à DLQ, e o motivo sai em log estruturado`)): [ExternalSignalRequestedRoute.java:49](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRoute.java#L49) (`.invoke(verdict -> LogContext.during(message.logFields(),`);
  - a contagem, quando uma mensagem alcança várias execuções: [WorkspaceDeletedRoute.java:46](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/WorkspaceDeletedRoute.java#L46) (`" workspaceId=%s eventId=%s pedidos=%d",`). Zero também é resultado: a linha sai do mesmo jeito.
- Ou o fato da recusa, quando alguém na tela espera a resposta: o pedido `run.signal-requested.v1` recusado grava `run.signal-rejected.v1` ([RunActivityCalls.java:116](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/RunActivityCalls.java#L116) (`activities.rejectSignal(new SignalRejection(input.workspaceId(),`)).
- O esquema do tipo em `packages/contracts`. Sem ele, o span sai como `process unknown` ([MessageSpan.java:89](../../packages/outbox/src/main/java/dev/processplatform/outbox/MessageSpan.java#L89) (`return messages.published(type) ? type : UNKNOWN_TYPE;`)), a menos que o serviço declare o tipo: entre os comandos internos dele, como o `run` faz com os sete que tem ([InternalCommands.java:14](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/InternalCommands.java#L14) (`public static final Set<String> TYPES = Set.of("run.cancel-requested.v1",`)), ou entre os fatos que o stream dele trata, como o `board` faz com os que ficam só na outbox ([TracedFacts.java:31](../../apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters/in/stream/TracedFacts.java#L31) (`.withSchemasAndCommands(OutboxFacts.READ);`)).
- O registro da execução já encerrada, com as chaves. Na difusão de sinal ela entra pelo id na linha da rota, que sai com as chaves ([SignalThrownRoute.java:62](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/SignalThrownRoute.java#L62) (`() -> LOG.infof("Sinal difundido: sinal=%s inscritas=%d entregues=%d"`)); as outras linhas do cliente do Temporal ainda saem sem elas ([TemporalExecutionEngine.java:433](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalExecutionEngine.java#L433) (`LOG.infof("Workflow encerrado; o pedido não muda nada run=%s",`)), porque o cliente do Temporal roda em outra thread ([TemporalExecutionEngine.java:493](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalExecutionEngine.java#L493) (`.runSubscriptionOn(Infrastructure.getDefaultWorkerPool());`)). O modelo certo é o do início: [TemporalExecutionEngine.java:200](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalExecutionEngine.java#L200) (`LogContext.during(logFieldsOf(run, cause),`).
- O teste da linha, no padrão de [ExternalSignalRequestedRouteTest.java:119](../../apps/backend/run/worker/src/test/java/dev/processplatform/run/worker/adapters/in/queue/ExternalSignalRequestedRouteTest.java#L119) (`void keepsTheKeysOfTheMessageInTheRefusal() {`).

O que a execução faz depois do sinal fica no trace do **início** dela, e não no do sinal ([0056-traces-no-temporal.md:31](../../docs/adr/0056-traces-no-temporal.md#L31) (`todas as atividades ficam no trace do início, mesmo as que vêm depois de um sinal`)). Quem liga os dois é o `runId`.

### Mensagem nova na outbox e no barramento

**A base registra sozinha**, para todo item gravado pela lib `outbox`

- Na gravação, o `traceparent` do span em andamento ([OutboxItem.java:95](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxItem.java#L95) (`TraceParent.current().ifPresent(`)) e a correlação.
- Na publicação, pela função `publisher`: o span `publish <tipo>` com link ([PublisherHandler.java:84](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L84) (`MessageSpan span = publisher.spanOf(item);`)), as chaves no MDC, o `WARN` da falha ([PublisherHandler.java:109](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L109) (`LOG.warnf(failure, "Outbox record failed; the batch resumes from it"`)) e a linha do lote ([PublisherHandler.java:67](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L67) (`LOG.infof("Outbox batch handled records=%d published=%d rejected=%d"`)).
- A mensagem que o esquema recusa: `ERROR` com os motivos ([OutboxPublisher.java:135](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxPublisher.java#L135) (`LOG.errorf("Outbox event rejected and not published eventId=%s type=%s"`)), `rejectedAt` no item e o span marcado ([PublisherHandler.java:94](../../packages/outbox/src/main/java/dev/processplatform/outbox/PublisherHandler.java#L94) (`span.failed(REJECTED_EVENT);`)).
- O atraso, pela função `sweep`, a cada minuto: `WARN` por item com mais de 2 minutos ([OutboxSweep.java:115](../../packages/outbox/src/main/java/dev/processplatform/outbox/OutboxSweep.java#L115) (`LOG.warnf("Outbox event overdue, republished by the sweep pk=%s",`)), a medida `OutboxPending` e o span `process sweep` da execução.

**Tem de ser escrito**

- O esquema, com o envelope inteiro; um teste confere que ele é o mesmo em todos ([check-contracts.spec.ts:100](../../packages/contracts/src/check-contracts.spec.ts#L100) (`function envelopeOf(schema: ContractFile): Record<string, unknown> {`)). Copie [run.external-signal-requested.v1.json:70](../../packages/contracts/schemas/run.external-signal-requested.v1.json#L70) (`"traceparent": {`).
- Os exemplos, com um `with-traceparent.json` em `valid/`, como os outros eventos do barramento.
- Comando interno sem esquema: a lista de quem publica ([OutboxItem.java:34](../../packages/run-persistence/src/main/java/dev/processplatform/run/persistence/OutboxItem.java#L34) (`.withSchemasAndCommands(InternalCommands.TYPES);`)). O custo é a publicação sem conferência. O span leva o nome do comando, na ida e na volta, quando a mesma lista chega ao publicador e a quem consome, como no `run` ([InternalCommands.java:14](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/InternalCommands.java#L14) (`public static final Set<String> TYPES = Set.of("run.cancel-requested.v1",`)).
- O destino no Terraform ([main.tf:248](../../infra/terraform/envs/local/data/main.tf#L248) (`message_destinations = {`)). Tipo sem destino é publicado e não chega a ninguém, sem erro.
- A rota ou o consumidor de quem recebe, com o que está nas seções dele.
- Serviço que ganha outbox: as funções `publisher` e `sweep` ([serverless.yml:121](../../apps/backend/run/consumer/serverless.yml#L121) (`QUARKUS_LAMBDA_HANDLER: publisher`) e [serverless.yml:142](../../apps/backend/run/consumer/serverless.yml#L142) (`QUARKUS_LAMBDA_HANDLER: sweep`)) e o bloco EMF ([application.properties:47](../../apps/backend/run/consumer/src/main/resources/application.properties#L47) (`quarkus.log.handler.console."emf".format=%s%n`)), sem o qual a `OutboxPending` sai dentro do JSON.

## Conferir no ambiente local

Suba a pilha e implante de novo o que mudou, porque o endereço do Collector é lido no deploy ([guia da observabilidade local](./observabilidade-local.md)):

```bash
pnpm nx run infra-local-observability:apply
pnpm nx deploy <serviço>
pnpm nx docker:run run-worker
```

Faça a ação pela tela, copie o `X-Request-Id` da resposta na aba de rede do navegador e confira, na ordem:

1. **Log da cadeia.** No dashboard **Logs**, cole o id em `requestId`: aparecem o BFF, a API, o publicador e os consumidores. As linhas do workflow não têm esse id; procure-as pela execução. A linha chega cerca de 10 s depois.

   ```logql
   {service_name=~".+"} |= `<requestId>`
   {service_name="run-worker"} |= `<runId>`
   {service_name="run-worker", level="WARN"}
   ```

2. **Trace do pedido e das mensagens.** O `traceId` da linha leva ao trace. Para ir do pedido aos consumidores, e para achar um tipo de mensagem ou uma falha:

   ```text
   { link:traceID = "<id do trace de origem>" }
   { resource.service.name = "run-worker" && name = "process run.external-signal-requested.v1" }
   { resource.service.name = "run-worker" && status = error }
   ```

3. **Medida por rota.** No dashboard **Serviço**, escolha o serviço: a rota nova aparece com o modelo do caminho, cerca de 30 s depois.
4. **Medida de negócio.** Procure a linha EMF pelo nome da medida, no Loki ou direto no grupo:

   ```logql
   {service_name="board-consumer"} |= `CloudWatchMetrics` |= `MessageAge`
   ```

   ```bash
   AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test aws --endpoint-url http://localhost:4566 --region us-east-1 \
     logs filter-log-events --log-group-name /ecs/run-worker --filter-pattern '"CloudWatchMetrics"'
   ```

   A linha certa tem o `_aws` na raiz do JSON. Se ela vem inteira dentro do campo `message` de outro JSON, falta o bloco EMF.

5. **Execução.** A linha do tempo na tela mostra o fato com texto, e não com o nome do tipo. Para o sinal e o timer, veja o histórico no Temporal:

   ```bash
   bash infra/local/scripts/temporal-cli.sh workflow show --workflow-id <runId>
   ```

6. **O caminho que falha.** Provoque a recusa e confira a linha `WARN` com o motivo. Confira também que nada ficou na DLQ, pelo passo 1 do [runbook](../runbooks/reprocessar-dlq-e-falhas-de-lote.md).

Se uma linha não aparece no Loki, confira o grupo no CloudWatch do Floci antes de concluir que ela não foi escrita: o Collector perde o evento atrasado ([observabilidade-local.md:72](../../docs/guides/observabilidade-local.md#L72) (`não chega ao Loki`)).

## Lacunas da base

O que a base não cobre hoje. O plano de um recurso que passa por uma delas diz isso.

1. **A `OutboxPending` do `integration` não vira medida.** O `integration-consumer` tem a função `sweep` ([serverless.yml:174](../../apps/backend/integration/consumer/serverless.yml#L174) (`QUARKUS_LAMBDA_HANDLER: sweep`)), mas o `application.properties` dele não tem o bloco EMF, só o JSON do log ([application.properties:12](../../apps/backend/integration/consumer/src/main/resources/application.properties#L12) (`quarkus.log.console.json.key-overrides=timestamp=time`)).
2. **Nenhum alarme, e painel de medida de negócio só o da execução.** O painel **Execução** lê as medidas de erros, escalações e sinais do `run-worker`; as outras medidas de negócio, as de mensagem e as do Temporal não têm painel. Os demais dashboards só leem as medidas dos spans de servidor, e os alarmes esperam o ADR 0011 ([0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:27](../../docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md#L27) (`alarmes, dashboards, WAF, CloudFront e deletion protection seguem esperando os gatilhos de lá`)). Mensagem na DLQ, outbox parada e incidente aberto não avisam ninguém.
3. **`integration` sem `workspaceId` e `operationId` no `mdc`.** O `access`, o `board`, o `process`, o `run` e o `task` têm o `RequestCapture`.
4. **Do `run-worker` ao `process`, o `requestId` se perde.** Não há pedido HTTP de entrada de onde repassar o id, e o cliente não põe o `correlationId` no cabeçalho ([ProcessClient.java:19](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/rest/ProcessClient.java#L19) (`@RegisterRestClient(configKey = "process")`)): o `process` gera um id novo. O elo é só o trace.
5. **Linhas do workflow e das atividades sem `operationId`.** Elas têm as chaves do SDK e o `run=` no texto. A busca pelo `requestId` para no início do workflow.
6. **Linhas do cliente do Temporal sem chave nenhuma**, fora a do início. A do encerramento nem cita a execução ([TemporalExecutionEngine.java:391](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/out/engine/TemporalExecutionEngine.java#L391) (`LOG.infof("Workflow já encerrado ou desconhecido; o encerramento não "`)).
7. **Incidente sem linha de log** quando a causa é tarefa vencida, vaga vencida ou execução filha. Só o fato o registra.
8. **Repetição descartada em silêncio** no workflow: a resposta de marco já recebida ([InterpreterWorkflow.java:629](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L629) (`if (!answered.add(answer.eventId())) {`)) e o vencimento da vaga já recebido ([InterpreterWorkflow.java:622](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/InterpreterWorkflow.java#L622) (`if (expiries.add(expiry.eventId())) {`)).
9. **A `MessageAge` não existe no `integration-consumer`**: o handler só registra a contagem do lote ([InboxHandler.java:67](../../apps/backend/integration/consumer/src/main/java/dev/processplatform/integration/consumer/adapters/in/queue/InboxHandler.java#L67) (`LOG.infof("Inbox batch handled messages=%d failed=%d",`)) e o resultado de cada evento.
10. **Mensagem entregue sem linha própria** no `run-worker`, que só registra o lote ([InboxPoller.java:332](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/InboxPoller.java#L332) (`LOG.infof("Lote da run-inbox: recebidas=%d entregues=%d sem_rota=%d"`)). O sucesso de um tipo se vê pelo span e pela propriedade `messageType` da `MessageAge`.
11. **O `code` da recusa não está em log nem em medida**: um `409` não diz qual regra recusou.
12. **SDK da AWS fora do trace.** O `telemetry.enabled` das extensões da Amazon do Quarkus vem desligado, e nenhum serviço o liga; em Go, não há instrumentação. A demora do DynamoDB só aparece somada na da rota.
13. **Sem trace**: o leitor do stream do `run`, que só registra ([0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md:32](../../docs/adr/0055-traces-nas-mensagens-link-e-traceparent-no-envelope.md#L32) (``o leitor de stream do `run` fica sem span``)), e as agendas do Temporal ([0056-traces-no-temporal.md:31](../../docs/adr/0056-traces-no-temporal.md#L31) (`HTTP e sinal nascidos das agendas do Temporal ficam sem trace`)).
14. **A duração do workflow não está no trace** ([0056-traces-no-temporal.md:31](../../docs/adr/0056-traces-no-temporal.md#L31) (`o trace não mostra a duração do workflow`)).
15. **O navegador não registra nada**: erro de tela, lentidão e ação abandonada não chegam a lugar nenhum, e o `requestId` do erro não aparece para a pessoa.
16. **Uma execução longa não cabe na pilha local**: o Loki e o Prometheus guardam 24 h ([loki.yaml:55](../../infra/terraform/modules/observability-stack/config/loki.yaml#L55) (`retention_period: 24h`)), e o Tempo perde os traces com a tarefa.
17. **Chaves de correlação fixas.** `taskId`, `boardId`, `incidentId` e a execução filha não estão na lista do `LogContext`; vão no texto da mensagem.
18. **Uma dimensão só por serviço em Java.** O `run`, o `run-consumer` e o `run-worker` caem em `Service` igual a `run`; a aplicação fica na propriedade `Application` ([MetricLines.java:153](../../packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java#L153) (`root.put(SERVICE, serviceName).put(APPLICATION_PROPERTY, application);`)). O `MetricLines` não aceita outra dimensão ([MetricLines.java:150](../../packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java#L150) (`dimensions.addArray().add(SERVICE);`)); o `metrics.go` aceita.
19. **Disputa de gravação repetida sem registro** no `run`. A gravação que perde a disputa de versão tenta de novo sem linha de log nem medida ([RunWrites.java:31](../../apps/backend/run/core/src/main/java/dev/processplatform/run/core/application/service/RunWrites.java#L31) (`.retry().atMost(ATTEMPTS - 1L);`)), e só a última recusa aparece, como `409`. O `board` e o `task` a registram.

## O que não foi conferido

- Nada aqui foi visto rodando: a pilha local estava desligada quando o guia foi escrito. As citações são do código, dos testes e dos ADRs.
- O `traceparent` no item que uma **atividade** do workflow grava. A lib o pega do span em andamento, e a gravação roda depois de uma leitura assíncrona; não há teste desse caso no `run-worker` nem na `run-persistence`.
- As chaves do SDK do Temporal na linha JSON: foram lidas nas fontes do `temporal-sdk` 1.42.0, e não numa linha de log.
- O nome do span do cliente REST em Java, que o Collector refaz.
- A extração das métricas EMF pela CloudWatch: não existe conta AWS.
- As consultas da seção [Conferir no ambiente local](#conferir-no-ambiente-local): as com `name` e `status` vêm da documentação do Tempo, a do histórico vem da CLI do Temporal, e nenhuma foi executada.

Situação: FINAL

# Retorno 2: observabilidade do pacote 1 da entrega 13 (#179, #180, #181)

Cobre o que o primeiro agente deixou escrito e o que foi terminado agora. **Nada foi compilado, formatado nem testado** depois das edições desta rodada (proibição do pedido): a compilação das 19:49 não inclui o que está marcado com "agora". Nenhum commit.

Caminhos encurtados: `W/` é `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/`, `IW` é `W/in/engine/InterpreterWorkflow.java`, `RP/` é `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/`.

## 1. Tabela da auditoria

| Coisa nova                                                       | Tipo no checklist               | Vem sozinho                                                                                                                                      | O que faltava                                                               | O que foi feito                                                                                             | Onde                                                                                                                |
| ---------------------------------------------------------------- | ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Erro lançado, capturado e propagado                              | Efeito e fato                   | Linha do tempo, outbox, correlação, `traceparent`                                                                                                | Medida                                                                      | `ErrorThrown`, `ErrorCaught`, `ErrorPropagated`                                                             | `RP/EventMeasures.java`, ligado em `RP/DynamoRuns.java:154`                                                         |
| Erro sem captura (`unhandled-error`)                             | Incidente                       | Fato e lista de incidentes                                                                                                                       | Linha `WARN` e medida                                                       | Linha com ativação, origem, código, nome e operação; `ErrorUnhandled`                                       | `IW:1878` e `EventMeasures`                                                                                         |
| Erro sem captura de etapa que outro erro do mesmo passo encerrou | Workflow                        | Nada                                                                                                                                             | Linha                                                                       | `INFO`; teste escrito agora                                                                                 | `IW:1885`                                                                                                           |
| Resolução `fail` sem borda que a capture                         | Incidente                       | Fato                                                                                                                                             | Linha `WARN`                                                                | Linha com código `effect_uncertain`                                                                         | `IW:1057`                                                                                                           |
| Falha definitiva de atividade como erro BPMN                     | Efeito                          | `activity_failed` no worker Go, fatos                                                                                                            | Medida                                                                      | `ErrorThrown` com `origin` `activity`; sem captura, a linha antiga "Atividade parou num incidente" continua | `EventMeasures`                                                                                                     |
| Escalação lançada, capturada, sem captura e propagada            | Efeito e fato                   | Como o erro                                                                                                                                      | Medida                                                                      | `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved`, `EscalationPropagated`                      | `EventMeasures`                                                                                                     |
| `childEscalated` (filha para mãe)                                | Sinal de workflow para workflow | Span `SignalExternalWorkflow:childEscalated`                                                                                                     | Linha da repetida, contagem e códigos com a mãe encerrada, prova do span    | Linhas, `EscalationDiscarded` e teste do span                                                               | `IW:1566`, `IW:1579`, `IW:1595`, `IW:1616`                                                                          |
| Sinal lançado e capturado                                        | Efeito e fato                   | Como o erro                                                                                                                                      | Medida                                                                      | `SignalThrown`, `SignalCaught`                                                                              | `EventMeasures`                                                                                                     |
| `signalBroadcast` no workflow                                    | Sinal                           | Span `SignalWorkflow:signalBroadcast`                                                                                                            | Descartes em silêncio; prova do span                                        | Linha e `SignalDiscarded` com o motivo; asserção do span escrita agora                                      | `IW:1378`                                                                                                           |
| Sinal e escalação na fila quando a execução fecha                | Sinal                           | Nada                                                                                                                                             | Linha                                                                       | Descarte com motivo `run_closed`                                                                            | `IW:1134`                                                                                                           |
| Difusão pelas duas rotas                                         | Sinal que nasce de fila         | Tudo do `InboxPoller`                                                                                                                            | A contagem incluía execução encerrada; linha sem contexto; laço invisível   | `BroadcastSignal.Reach`; linha com inscritas, entregues e encerradas; `SignalBroadcastReach`                | `W/in/queue/SignalThrownRoute.java:62`, `SignalPublicationRequestedRoute.java:72`, `SignalReach.java:29`            |
| Entrega a execução encerrada                                     | Sinal                           | Nada                                                                                                                                             | Linha sem chaves no `mdc`                                                   | `deliver` devolve booleano; quem loga é a rota, uma vez                                                     | `W/out/engine/TemporalExecutionEngine.java:415`                                                                     |
| `run.signal-thrown.v1` e `run.signal-publication-requested.v1`   | Mensagem                        | Publicação, varredura, spans com nome, destino (`infra/terraform/envs/local/data/main.tf:253` e `:254`)                                          | Exemplo com `traceparent`; runbook                                          | Os dois exemplos (agora) e o runbook (agora)                                                                | `packages/contracts/examples/*/valid/with-traceparent.json`, `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md:24` |
| Span `unknown` dos comandos internos (M2)                        | Mensagem                        | Nada                                                                                                                                             | Nome                                                                        | Lista `InternalCommands` no `run-core`, usada na gravação, na publicação e no consumo                       | `W/in/queue/InboxPoller.java:67` e `:263`, `packages/outbox/.../MessageSpan.java`                                   |
| Marcadores `bpmn-errors`, `bpmn-escalations`, `bpmn-signals`     | Workflow                        | Ficam no histórico                                                                                                                               | Históricos na lista do replay com rastro; versão antiga que recebe o evento | Os três históricos na lista; motivo `events_off`, com teste agora                                           | `WorkflowTracingReplayTest`, `IW`                                                                                   |
| `CaughtByCaller` na entrada da filha                             | Entrada de workflow             | Fica no histórico do Temporal                                                                                                                    | Nada: não é decisão nem descarte                                            | Nada                                                                                                        |                                                                                                                     |
| Leitura `signalSubscriptions`                                    | Campo em rota que já existe     | `request_completed`, trace, medidas por rota                                                                                                     | Nada                                                                        | Nada                                                                                                        | `RunResponse.java:49`                                                                                               |
| Entrada externa `PUBLISH_SIGNAL`                                 | Rota e mensagem                 | `request_completed`, `requestId`, trace próprio (rota não confiável), item da outbox com correlação; aceite e carga recusada ficam nas recepções | A repetição da mesma chave não deixava nada                                 | Linha `INFO` com o `eventId` do primeiro (agora)                                                            | `packages/integration-persistence/.../DynamoInboundAcceptances.java:143`                                            |
| Painel local (M1)                                                | Painel                          | Nada                                                                                                                                             | Tudo                                                                        | Painel "Execução", com 7 quadros (agora)                                                                    | `infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json`, `main.tf:223` e `:245`            |

## 2. O que a conferência encontrou de errado e foi corrigido

1. **Escalação aplicada contada como perdida.** Quando o resultado da filha chega à mãe antes do sinal, a mãe aplica a escalação pelo resultado e fecha a filha; o sinal que vinha atrás saía como `no_child_waiting`. Agora a repetição é vista antes (`IW:1579`), e ele sai como `repeated`. Não muda comando nem histórico.
2. **Testes que faltavam**: a linha "Erro sem captura numa etapa que já saiu", o motivo `events_off` nos dois casos, a repetição depois de a filha fechar, o silêncio no replay e o span `SignalWorkflow:signalBroadcast`.
3. **Ressalva do reprocessamento.** A análise dizia que as duas mensagens são seguras de reprocessar. São, contra duplicação (`deliveryId`), mas `BroadcastSignal.execute` lê os inscritos na hora da entrega: execução que passou a escutar depois do lançamento também recebe o sinal antigo. O runbook diz isso.

O resto do que estava escrito confere com o pedido: nenhum valor de carga em log ou medida, log do workflow só pelo `Workflow.getLogger`, nenhuma chamada nova que gere evento. Os testes do workflow que o retorno anterior dava como faltando já estavam escritos.

## 3. Decisões

1. **Onde registrar a repetição da entrada externa.** Opções: (a) um campo `repeated` no `InboundAcceptance` e a linha na rota (o núcleo diz o resultado, mas três testes comparam o recibo repetido com o primeiro por igualdade e teriam de mudar); (b) a linha no adaptador que reconhece a repetição; (c) não registrar. Escolhida: (b). Por quê: a decisão já é tomada ali, o contrato do recibo ("a repetição devolve o mesmo") não muda, e sem a linha não há como ir do `requestId` do segundo pedido ao evento gravado. Fonte: `DynamoInboundAcceptances.settle`, `AcceptInboundMessageTest`, `FlociInboundAcceptancesTest`. Vale para os três tipos de entrada, e não só para `PUBLISH_SIGNAL`.
2. **Aceite e recusa da entrada externa sem linha nova.** Opções: logar os três resultados; logar só a repetição. Escolhida: a segunda. Por quê: a recepção já é o registro durável, e o guia manda não repetir em log o que o fato diz. O 409 de chave com outra carga segue a regra do erro de domínio, sem log.
3. **Ordem da repetição e da falta da filha.** Opções: manter; ver a repetição antes. Escolhida: a segunda, pelo item 1 da seção 2. Fonte: `ChildEscalations.missing` e `accept`.
4. **Nome da medida lido por `regexp`, e não por `json`.** Opções: `json` sobre `_aws.CloudWatchMetrics[0].Metrics[0].Name` (não confirmei que a expressão aceita chave começada por `_`); `regexp` sobre `"Name":"..."`, que aparece uma vez na linha. Escolhida: a segunda. Fonte: `MetricLines.line` e a documentação do LogQL.
5. **Intervalo `$__auto`.** Opções: `$__interval`, `$__range` ou `$__auto`. Escolhida: `$__auto`, que a documentação do Grafana recomenda para o Loki.
6. **Painel sem quadro de linhas de log.** Opções: incluir um quadro com as linhas de descarte; só as medidas. Escolhida: só as medidas, que é o que o pedido lista.
7. **README do módulo.** Ele não lista os painéis; ganhou só uma frase sobre o novo, por ser o único que lê medida de negócio.
8. **README das libs.** O de `outbox` e o de `run-persistence` descreviam o `OutboxSettings` e a lista de comandos internos como eram antes; corrigi as duas frases.

Decisões do primeiro agente, lidas no código (opções não registradas na fonte): uma medida por acontecimento, de valor 1; `Messages` virou record, para o `OutboxSettings` comparar por valor; o construtor de dois argumentos do `OutboxSettings` e as versões de dois argumentos do `MessageSpan` foram mantidos para os outros serviços.

## 4. Linhas de log

Todas sem valores de carga. As do workflow levam `run=` e `operação=` no texto.

| Nível  | Linha                                                              | Campos                                                               | Quando                                     |
| ------ | ------------------------------------------------------------------ | -------------------------------------------------------------------- | ------------------------------------------ |
| `WARN` | `Erro sem captura; a etapa para num incidente`                     | ativação, origem, código, erro                                       | Abre `unhandled-error`                     |
| `INFO` | `Erro sem captura numa etapa que já saiu; nada muda`               | etapa, código                                                        | Outro erro do mesmo passo encerrou a etapa |
| `WARN` | `Efeito incerto registrado como falha; a etapa para num incidente` | ativação, origem, código                                             | `fail` sem captura                         |
| `INFO` | `Escalação da filha descartada; nada muda`                         | filha, código, motivo                                                | A mãe não aplica                           |
| `WARN` | `Escalação da filha recusada pelo interpretador; nada muda`        | filha, código                                                        | Já existia; ganhou código e operação       |
| `INFO` | `Mãe já encerrada; as escalações da filha ficam sem destino`       | mãe, contagem, códigos                                               | A mãe recusa o sinal                       |
| `INFO` | `Sinal difundido descartado; nada muda`                            | sinal, motivo                                                        | A execução não aplica                      |
| `INFO` | `Sinal difundido`                                                  | inscritas, entregues, encerradas, lançou, `eventId`; chaves no `mdc` | Cada difusão, também com zero              |
| `INFO` | `Sinal externo difundido`                                          | O mesmo, com a integração                                            | Cada difusão de fora                       |
| `INFO` | `Evento externo repetido; nada foi gravado`                        | integração, tipo, `eventId`; chaves no `mdc`                         | Mesma `Idempotency-Key` e mesma carga      |

Saiu a linha `Workflow encerrado; o sinal não muda nada`, trocada pela lista de encerradas na linha da rota.

## 5. Medidas (EMF, `Service` = `run`)

| Medida                                                                                 | Propriedades                                                                         | Quando                                    |
| -------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | ----------------------------------------- |
| `ErrorThrown`, `ErrorCaught`, `ErrorPropagated`, `ErrorUnhandled`                      | `errorCode`; `origin` no lançamento                                                  | Depois de gravar o fato                   |
| `EscalationThrown`, `EscalationCaught`, `EscalationUnresolved`, `EscalationPropagated` | `escalationCode`; `origin` no lançamento e na sem captura; `interrupting` na captura | Depois de gravar o fato                   |
| `SignalThrown`, `SignalCaught`                                                         | `signalName`; `interrupting` na captura                                              | Depois de gravar o fato                   |
| `SignalBroadcastReach`                                                                 | `workspaceId`, `origin`, `signalName`, `subscribed`                                  | Cada difusão; o valor é quantas receberam |
| `SignalDiscarded`                                                                      | `signalName`, `reason`                                                               | Cada descarte                             |
| `EscalationDiscarded`                                                                  | `escalationCode`, `reason`                                                           | Cada descarte                             |

Motivos: `repeated`, `run_closed`, `events_off`, `not_listening`, `no_child_waiting`, `refused`, `mother_closed`. "Entregues" conta o que o Temporal aceitou; a execução ainda pode descartar.

## 6. Testes

Escritos agora:

- `InterpreterWorkflowErrorsTest.theErrorOfAStepAnotherErrorAlreadyEndedLeavesALineAndNoIncident`
- `InterpreterWorkflowEscalationsTest.theEscalationAlreadyAppliedIsARepetitionAfterTheChildCloses` e `theVersionWithoutEscalationEventsDiscardsTheOneItReceives`
- `InterpreterWorkflowSignalEventsTest.theVersionWithoutSignalEventsDiscardsTheOneItReceives`
- `WorkflowMeasuresTest.theReplayRepeatsNeitherTheLineNorTheMeasureOfTheDiscard`
- `WorkflowTracingReplayTest`: um `signalBroadcast` na execução com rastro e a asserção do span
- `DynamoInboundAcceptancesTest.theReplayLeavesALineThatPointsToTheStoredEvent` e `theFirstAcceptanceIsNotLoggedAsAReplay`
- `observability_stack.tftest.hcl`, run `grafana_provisions_the_run_dashboard` (linha 238)

Do primeiro agente, conferidos por leitura: os de `BroadcastSignalTest`, `SignalDeliveryTest`, `SignalBroadcastRoutesTest`, `InboxPollerTracingTest`, `OutboxWiringTest`, `MessageSpanTest`, `TracedBatchesTest`, `DynamoRunsMetricTest`, os demais do workflow, o do span `SignalExternalWorkflow:childEscalated` e os três históricos na lista do `WorkflowTracingReplayTest`.

Sem teste, por não achar como provocar de forma determinística:

- o motivo `refused` (`IW:1616`): a mãe só chega ali com a filha aberta, e nesse estado o interpretador aceita;
- o `no_child_waiting` de dentro do `escalateMissed` (`IW:1643`): depende de o resultado da filha chegar antes de dois sinais. O mesmo motivo tem teste pelo outro caminho.

## 7. Histórico gravado

Nada mudou. Não há chamada nova que gere evento; os `getVersion` são consultados na mesma ordem de antes. Nenhum JSON de `histories/` foi tocado.

## 8. Lacunas da base que o pacote herda (não corrigidas)

1. Bloco EMF ausente no `integration-consumer`: a `OutboxPending` da varredura que cobre o `run.signal-publication-requested.v1` sai dentro do JSON (`apps/backend/integration/consumer/serverless.yml:174`; nenhum `emf` no `application.properties` dele).
2. Linhas do cliente do Temporal sem chaves no `mdc`: `TemporalExecutionEngine.java:391`, `:399`, `:403` e `:433`. A do sinal difundido saiu desse grupo.
3. Incidente sem linha de log: tarefa vencida (`IW:907`) e execução filha que falhou (`IW:2235`).
4. Repetição em silêncio: vencimento de vaga (`IW:622`) e resposta de marco (`IW:629`).
5. `RequestCapture` ausente no `integration`, no `process` e no `access`: a `request_completed` da entrada externa sai sem `workspaceId`.
6. `code` da recusa fora do log da requisição: o padrão é só método, rota, status e duração (`packages/rest-errors/src/main/resources/META-INF/microprofile-config.properties:6`). Atinge o 409 e o 422 da entrada externa.
7. Chaves de correlação fechadas (`packages/outbox/.../LogContext.java:37`): integração, sinal e execução filha vão no texto.
8. Disputa de gravação repetida sem registro (`apps/backend/run/core/.../RunWrites.java:31`).

## 9. Como conferir na pilha local

Aplicar de novo o `infra-local-observability` (painel novo) e implantar `run-worker`, `run-consumer` e `integration`.

- Painel: Grafana, **Execução**.
- Erro sem captura: `{service_name="run-worker", level="WARN"} |= "Erro sem captura"`.
- Escalação: `{service_name="run-worker"} |= "scalaç" |= "<runId>"`.
- Difusão: `{service_name="run-worker"} |= "ifundido" |= "<eventId>"`; publicar um nome que ninguém escuta mostra `inscritas=0`.
- Medida: ``{service_name="run-worker"} |= `CloudWatchMetrics` |= `SignalBroadcastReach` ``.
- Repetição de fora: enviar duas vezes com a mesma `Idempotency-Key` e procurar `{service_name="integration"} |= "Evento externo repetido"`.
- Traces: `{ name = "process run.signal-thrown.v1" }`, `{ name = "SignalWorkflow:signalBroadcast" }`, `{ name = "SignalExternalWorkflow:childEscalated" }`; os comandos internos já não aparecem como `process unknown`.

## 10. Arquivos

- **run-core**: `BroadcastSignal`, `SignalDelivery`, `InternalCommands` (novo), `BroadcastSignalTest`.
- **run-consumer**: `UseCases`, `OutboxWiringTest`.
- **run-worker**: `InterpreterWorkflow` (agora), `WorkflowMeasures` (novo), `SignalReach` (novo), `InboxPoller`, `SignalThrownRoute`, `SignalPublicationRequestedRoute`, `TemporalExecutionEngine`; testes `CapturedLog`, `CapturedMeasures` (novo), `WorkflowMeasuresTest` (novo, agora), `InterpreterWorkflowErrorsTest`, `InterpreterWorkflowEscalationsTest`, `InterpreterWorkflowSignalEventsTest` e `WorkflowTracingReplayTest` (agora), `InboxPollerTracingTest`, `SignalBroadcastRoutesTest`, `SignalDeliveryTest`; `README.md` (agora).
- **run**: `README.md` (agora).
- **run-persistence**: `DynamoRuns`, `OutboxItem`, `EventMeasures` (novo), `DynamoRunsMetricTest`; `README.md` (agora).
- **outbox**: `MessageSpan`, `Messages`, `MetricLines`, `OutboxPublisher`, `OutboxSettings`, `PublisherHandler`, `MessageSpanTest`, `TracedBatchesTest`; `README.md` (agora).
- **integration-persistence** (agora): `DynamoInboundAcceptances`, `DynamoInboundAcceptancesTest`.
- **integration** (agora): `README.md`.
- **contracts** (agora): os dois `with-traceparent.json`.
- **infra** (agora): `observability-stack/config/grafana-dashboard-runs.json` (novo), `main.tf`, `README.md`, `tests/observability_stack.tftest.hcl`.
- **docs**: ADR 0055 (linha 18, já escrita), ADR 0057 (agora: item "Observabilidade" e a consequência do laço), `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` (agora).

A frase das inscrições em `signalSubscriptions` já estava no ADR 0057 (linha 56, commit `48e5a2e2e`); não mexi.

## 11. O que não foi conferido

- Nenhuma compilação, Spotless, Biome, `terraform fmt` ou teste sobre as edições desta rodada.
- As consultas do painel nunca rodaram contra um Loki; foram escritas pela documentação do LogQL e do Grafana.
- O limite de 65.536 bytes da task definition do Grafana: os painéis somam cerca de 35 KB já escapados (medido por script, sem o resto da definição); quem confirma é o `terraform test`.
- Nada foi visto na pilha local.

## 12. Fora dos arquivos permitidos, a atualizar por quem orquestra

- `docs/guides/observabilidade-de-recurso-novo.md` (na `main`): a tabela de medidas, a lista de painéis, "nenhum painel de medida de negócio" (lacuna 3) e o span sem nome dos comandos internos (lacuna 2) mudam com este pacote; as citações de linha do `InterpreterWorkflow` e do `TemporalExecutionEngine` se deslocam.
- `docs/guides/observabilidade-local.md` (na `main`): a lista de painéis não tem o "Execução".
- ADR 0051, linha 17: fala em um dashboard provisionado; com este são cinco.

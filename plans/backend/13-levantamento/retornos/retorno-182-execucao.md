# F4 (issue #182), execução das mensagens: retorno

Situação: FINAL

Tudo o que o pedido lista está escrito. Nada foi compilado, formatado nem testado, e nada tem commit. Os números de linha são os de antes do Spotless.

Abreviações: `E` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `Q` = o mesmo com `in/queue`; `O` = o mesmo com `out/engine`; `C` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`; `P` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`; `A` = `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest`; `I` = `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`.

## Antes de validar

1. **`messages.json` não existe.** O nome já está nas duas listas (`RecordedHistoriesReplayTest` e `WorkflowTracingReplayTest`), e os dois testes falham até o arquivo ser gravado. O comando está no README do worker: `RECORD_HISTORIES` com `--tests '*InterpreterWorkflowMessagesTest.theRunReceivesSendsAndCancelsTheActivityByMessage'`.
2. **OpenAPI** do `run` e da integração foram escritos à mão, na forma do gerador. O gerado prevalece.
3. **Citações de linha** do guia de observabilidade: 44 foram corrigidas contra o arquivo de hoje. Se o `spotlessApply` mudar linhas, elas precisam de nova conferência.

## O que foi entregue

| Item                      | O que foi feito                                                                                                                               | Onde                                                                                                                                                                                                                                                    |
| ------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Envio                  | fato `run.message-sent.v1` na transação da projeção; entrega pelo nome às esperas das outras execuções; webhook `message.sent`                | `C/domain/model/ProcessRun.java:1463`, `P/MessageBodies.java:34`, `Q/MessageSentRoute.java:40`, `C/application/service/PublishMessage.java:96`, `I/domain/model/WebhookEvent.java:17`, `infra/terraform/envs/local/data/main.tf:257-259`                |
| 2. Recebimento endereçado | rota da API, comando, rota do worker, update com validador, fato da recusa                                                                    | `A/RunMessagesResource.java:81`, `C/application/service/RequestMessage.java:52`, `Q/MessageRequestedRoute.java:45`, `C/application/service/DeliverMessage.java:56`, `C/application/service/RejectMessage.java:50`, `O/TemporalExecutionEngine.java:437` |
| 3. Entrada externa        | `PUBLISH_MESSAGE`, o comando e a rota                                                                                                         | `I/domain/model/InboundKind.java:12`, `I/domain/model/InboundPayload.java:112`, `Q/MessagePublicationRequestedRoute.java:44`                                                                                                                            |
| 4. Workflow               | marcador `bpmn-messages`, consultado só quando há mensagem                                                                                    | `E/InterpreterWorkflow.java:333`, `:612`, `:623`, `:877`, `:1485`, `:2024`; `E/MessageExchange.java`                                                                                                                                                    |
| 5. Fatos e contratos      | sete fatos, três esquemas com `traceparent` e exemplos, contagens (26 esquemas, 325 exemplos), rota no `serverless.yml`, matriz de permissões | `C/domain/model/RunFact.java:52`, `packages/contracts/`, `apps/backend/run/serverless.yml:123`, `PermissionMatrixTest` do `run`                                                                                                                         |
| 6. Observabilidade        | seção própria, abaixo                                                                                                                         |                                                                                                                                                                                                                                                         |
| 7. Documentação           | READMEs do `run`, do worker, da integração, do consumer, do `run-persistence` e do `contracts`; ADRs 0040, 0043, 0048 e 0057; runbook; guia   | `docs/` e cada projeto                                                                                                                                                                                                                                  |
| 8. Testes                 | lista por projeto no fim                                                                                                                      |                                                                                                                                                                                                                                                         |

A integração não ganhou operação HTTP, então os testes de paridade dela não mudaram. O `GatewayRoutesParityTest` do `run` não precisou de edição: não conferido em execução.

## Requisitos da F4 nesta camada

Os requisitos de declaração, leitura e validação (01:01-030, 279, 280, 284, 455 a 458, 466 a 468, 571, 649; 03:03-070, 071, 131; 07:07-099, 113; 11:11-051, 052) são do núcleo e do painel. Aqui não houve o que fazer além de carregar o documento.

| Requisito            | Feito                                                                               | Onde                                            |
| -------------------- | ----------------------------------------------------------------------------------- | ----------------------------------------------- |
| 01:01-584            | fim, lançamento, captura e borda na execução                                        | `E/InterpreterWorkflow.java:1485`, `:2024`      |
| 03:03-061            | mensagem entre execuções, da outbox à espera                                        | `Q/MessageSentRoute.java:40`                    |
| 03:03-062, 03:03-072 | carga conferida na execução que recebe; o campo divergente fica de fora e é avisado | `E/MessageExchange.java:104`, `:137`            |
| 07:07-115            | sem chave de saída, a carga não entra na execução (regra do núcleo)                 | nada a mais aqui                                |
| 07:07-116            | tarefa de recebimento abre a ativação `message`, sem tarefa                         | `E/InterpreterWorkflow.java:2024`               |
| 10:10-008            | a execução não recebe o que envia; endereçada, vai a uma ativação                   | `C/application/service/PublishMessage.java:104` |
| 10:10-200, 10:10-202 | evento intermediário envia e recebe; a borda muda o caminho                         | `E/InterpreterWorkflow.java:1485`               |

## Critério de aceite de observabilidade

| Item                                                                           | Situação                                                   | Prova                                                                                                                                                                   |
| ------------------------------------------------------------------------------ | ---------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Linha `INFO` por mensagem consumida, em cada rota, inclusive com zero          | escrito                                                    | `Q/MessageReport.java:55`; `MessageRoutesTest` (as três rotas; o zero em `theMessageNobodyAwaitsIsLoggedAndMeasuredAsZero`)                                             |
| `MessageDeliveries` uma vez por mensagem, com tipo, nome e resultado, e o zero | escrito                                                    | `MessageRoutesTest.assertMeasured`                                                                                                                                      |
| Linha da repetida e da ativação que deixou de esperar                          | escrito                                                    | `E/MessageExchange.java:167`; `InterpreterWorkflowMessagesTest`: `theRepeatedMessageIsAnsweredTheSameAndAppliedOnce` e `refusesTheMessageThatTheActivationDoesNotAwait` |
| `WARN` e linha do tempo da borda que cancela a atividade                       | escrito, sem o texto do painel                             | `E/MessageExchange.java:153`; `theCancelledActivityLeavesAWarningWithoutTheValues`; fato `run.activity-cancelled.v1`                                                    |
| Três mensagens com esquema, exemplo, destino, rota e runbook                   | escrito                                                    | `packages/contracts/`, `main.tf:257-259`, `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md:25`                                                                        |
| `traceparent` no item de `run.message-sent.v1`                                 | escrito                                                    | `MessageSentTraceTest`, no `run-worker`: a API do OpenTelemetry não está no classpath de compilação dos testes do `run-persistence`                                     |
| Rota pelo BFF e texto de `activation_not_waiting`                              | **falta**                                                  | é do BFF e do painel                                                                                                                                                    |
| `messages.json` nas duas listas; texto de cada fato                            | nas listas; **falta gravar o arquivo** e o texto no painel | item 1 de "Antes de validar"                                                                                                                                            |
| Painel "Execução" por resultado                                                | escrito; **falta conferir a consulta na pilha**            | `grafana-dashboard-runs.json:294`, `observability_stack.tftest.hcl:264`                                                                                                 |
| Nenhum valor da carga em log ou medida                                         | escrito                                                    | `MessageRoutesTest`, `InterpreterWorkflowMessagesTest` e `DynamoRunsMetricTest` comparam contra um valor secreto                                                        |

### Linhas e medidas novas

| Nível  | Começo da linha                                                                   | Quando sai                                            | Campos                                                                                                                                      |
| ------ | --------------------------------------------------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `INFO` | `Mensagem do processo consumida:`                                                 | cada mensagem nas três rotas                          | tipo, mensagem, messageId, resultado, esperas, receberam, execução, ativação, origem, remetente, eventId; o workspace e a operação no `mdc` |
| `INFO` | `Mensagem descartada; nada muda`                                                  | repetida, ativação que não espera, execução encerrada | run, ativação, mensagem, messageId, motivo, operação                                                                                        |
| `WARN` | `Carga da mensagem fora da estrutura declarada; os campos ficam de fora`          | ao aplicar a mensagem                                 | os mesmos ids e os nomes dos campos                                                                                                         |
| `WARN` | `Atividade em curso cancelada pela mensagem da borda; o efeito pode ter ocorrido` | borda que interrompe                                  | run, ativação, atividade, mensagem, messageId, operação                                                                                     |

| Medida                         | Valor                                         | Propriedades                                          |
| ------------------------------ | --------------------------------------------- | ----------------------------------------------------- |
| `MessageDeliveries`            | 1 quando uma espera recebeu, 0 quando nenhuma | `workspaceId`, `messageType`, `messageName`, `result` |
| `MessageDiscarded`             | 1                                             | `messageName`, `reason`                               |
| `MessageSent`, `MessageCaught` | 1, na gravação do fato                        | `messageName`; `interrupting` na captura              |

`mismatched` só aparece quando a espera tem chave de dados: sem ela, o núcleo não confere a carga.

## Decisões

| #   | Questão                                              | Opções                                                          | Escolhida                                                                                                        | Por quê e fonte                                                                                                                                                                                            |
| --- | ---------------------------------------------------- | --------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Reentrega da fila da mensagem entregue pelo nome     | escolher a espera de novo; gravar a escolhida antes de entregar | gravar (`P/DynamoMessageDestinations.java:57`), com 30 dias                                                      | na reentrega, quem espera o nome pode ser outro, e a mesma mensagem agiria em duas execuções (ADR 0032). O prazo é o dos recibos. O IAM do worker já tem as ações na tabela (`services.auto.tfvars:74-78`) |
| 2   | Quem reconhece a repetida                            | id fixo no update; o workflow, por `messageId#activationId`     | o workflow (`E/MessageExchange.java:57`)                                                                         | com o id fixo, o Temporal responde sem o workflow ver, e a repetição não deixa linha nem medida                                                                                                            |
| 3   | Como a rota sabe da carga divergente                 | consultar depois; resposta do update                            | resposta do update, por um ensaio do passo no handler                                                            | a linha e a medida da rota precisam do resultado na hora                                                                                                                                                   |
| 4   | Aplicar no handler ou na fila do laço                | handler; fila                                                   | fila, como o sinal                                                                                               | mantém a ordem dos passos e a regra da pausa (ADR 0043)                                                                                                                                                    |
| 5   | Segunda mensagem para uma espera com outra a caminho | aceitar e recusar depois; recusar já                            | recusar no validador                                                                                             | quem mandou sabe na hora; a borda que não interrompe continua aceitando                                                                                                                                    |
| 6   | Onde fica quem espera cada mensagem                  | só na tabela; também no agregado                                | no agregado (`C/domain/model/MessageListening.java:20`), com a diferença na tabela                               | é o modelo dos sinais, e a API mostra `messageSubscriptions` sem consultar o `process`                                                                                                                     |
| 7   | Espera de mensagem na leitura da execução            | reusar `signal`; valor próprio                                  | `waiting: message`                                                                                               | os fatos de espera já são próprios, por decisão do pedido                                                                                                                                                  |
| 8   | Registrar a atividade cancelada (D23)                | só o `run.activity-withdrawn.v1`; fato a mais                   | `run.activity-cancelled.v1`, além do de retirada                                                                 | o de retirada não diz que o efeito pode ter ocorrido                                                                                                                                                       |
| 9   | Atividade que ainda não saiu do workflow             | avisar também; não avisar                                       | não avisar (`E/InterpreterWorkflow.java:1507`)                                                                   | não houve efeito                                                                                                                                                                                           |
| 10  | Nome do evento no webhook                            | o tipo do barramento; nome público                              | `message.sent`, com a busca pelo tipo do barramento à parte (`I/domain/model/WebhookEvent.java:61`)              | o pedido fixa `message.sent`, e o fato é `run.message-sent.v1`                                                                                                                                             |
| 11  | Remetente na linha da mensagem da tela               | id da pessoa; nenhum                                            | nenhum (`-`)                                                                                                     | a pessoa está na linha do tempo; o id dela não serve a quem lê a linha                                                                                                                                     |
| 12  | Medidas além da pedida                               | só `MessageDeliveries`; acrescentar as do padrão dos sinais     | `MessageSent`, `MessageCaught` e `MessageDiscarded`                                                              | sem elas o painel não mostra o envio, a captura e o descarte, como faz com o sinal                                                                                                                         |
| 13  | Limites do Sonar no worker                           | crescer as classes; colaboradores                               | `MessageExchange`, `MessageViews`, `MessageTranslation`, `EngineRejections`, `ActivityContexts`, `MessageBodies` | o `InterpreterWorkflow` estava em 20 dependências. O limite não foi medido depois                                                                                                                          |

## Histórico gravado

Nenhum JSON existente mudou. O cancelamento da atividade passou a usar um escopo próprio (`E/RunActivityCalls.java:203`), que não gera comando no histórico; isso vem do funcionamento do SDK, e só o replay o confirma. As duas mudanças de comportamento do núcleo (dado capturado e saída da espera por sinal) foram conferidas por leitura: os testes do worker de sinal e de escalação comparam os efeitos, e não os dados, e nenhum precisou de ajuste.

## Ponto de extensão da F5

`PublishMessage.choose` (`C/application/service/PublishMessage.java:96`): as chaves filtram as esperas antes da contagem, e a mensagem sem espera passa a ser guardada em vez de sair como `not_waiting`. O casamento por espera fica em `RunMessageWait.awaits`, no núcleo. A inscrição (`P/MessageSubscriptionItems.java:33`) terá de levar as chaves, e `MessageResult` ganha o `retained`.

## O que o painel e o BFF precisam saber

**Rota**: `POST /v1/workspaces/{workspaceId}/runs/{runId}/messages`, `executions:manage`, com `Idempotency-Key`.

```json
{
  "activationId": "token-2",
  "messageName": "pedido.recebido",
  "values": { "numero": 7 }
}
```

- `activationId` até 200 caracteres, `messageName` até 500 e `values` opcional: texto, número, booleano, nulo, lista ou linhas.
- `202`: `{ "activationId", "messageName", "receivedAt" }`. A mesma chave devolve o mesmo recibo.
- Recusas: `400 invalid_input`, `403 forbidden`, `404 not_found`, `409` com `activation_not_waiting`, `run_closed`, `idempotency_key_reused`, `migration_in_progress` ou `conflict`.

**Leitura da execução**: `activations[].waiting` ganha `message`, com `dueAt` quando há prazo. `messageSubscriptions[]` traz `activationId`, `step`, `stepName`, `messageName` e `exception` (`id`, `name`, `interrupting`, ou `null` quando é a própria etapa).

**Linha do tempo**: todos levam `runId`.

| Fato                            | Campos                                                                                          |
| ------------------------------- | ----------------------------------------------------------------------------------------------- |
| `run.message-wait-started.v1`   | `activationId`, `step`, `stepName`, `messageNames`, `dueAt?`                                    |
| `run.message-wait-withdrawn.v1` | `activationId`, `reason` (`interrupted` ou `path_ended`)                                        |
| `run.message-sent.v1`           | `step`, `stepName`, `messageName`, `values`                                                     |
| `run.message-caught.v1`         | `step`, `stepName`, `exception`, `exceptionName`, `messageName`, `interrupting`                 |
| `run.message-requested.v1`      | `activationId`, `messageName`, `messageId`, `values`                                            |
| `run.message-rejected.v1`       | `activationId`, `messageName`, `messageId`, `reason` (`run_closed` ou `activation_not_waiting`) |
| `run.activity-cancelled.v1`     | `activationId`, `step`, `stepName`, `activityTitle`, `messageName`                              |

A mensagem recebida pela própria etapa sai como `run.step-decided.v1`: com a saída `received` na espera por evento e com `exits` vazio na tarefa de recebimento.

**Integração**: tipo de entrada `PUBLISH_MESSAGE` (sem alvo), com `messageName` e `values`; evento de webhook `message.sent.v1`.

**Falta fora da minha lista**: a rota no BFF (`apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go`) e no README dele; a linha em `docs/guides/permissoes-por-rota.md`; os textos dos sete fatos e do `waiting: message` no painel; `PUBLISH_MESSAGE` e `message.sent.v1` nas telas da integração.

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless, `terraform fmt` e `test`, replay e Sonar. Fiz só checagem de texto: chaves, imports, colunas, JSON e YAML que abrem, e os três `check-*` de `tools/ai`, que passam.
- Os valores esperados nos testes vêm da leitura do código.
- As tabelas de Markdown foram alinhadas por script, e não pelo Biome.
- O tamanho da política da `run-inbox`, que ganhou três regras (20 no total), contra o limite do SQS.
- A consulta do painel na pilha local.

## Bloqueios

Nenhum. Nenhuma dependência nova, e o núcleo não precisou de mudança.

## Arquivos

- **`run-core`**: novos: `DeliverMessage`, `PublishMessage`, `RejectMessage`, `RequestMessage`, `AddressedMessage`, `MessageListener`, `MessageListening`, `MessageReceipt`, `MessageResult`, `MessageSubscription`, `MessageTarget`, `MessageVerdict`, `MessageDelivery`, `MessageDestinations`, `MessageWaits`; alterados: `Activation`, `Change`, `InterpreterEffect`, `ProcessRun`, `RunFact`, `Runs`; testes novos: `PublishMessageTest`, `RunMessagesTest`, `AddressedMessageTest`, `MessageListeningTest`, `ProcessRunMessagesTest`; testes alterados: `InMemoryRuns`.
- **`run-worker`**: novos: `ActivityContexts`, `EngineRejections`, `MessageExchange`, `MessageRejection`, `MessageTranslation`, `MessageViews`, `MessagePublicationRequestedRoute`, `MessageReport`, `MessageRequestedRoute`, `MessageSentRoute`; alterados: `README.md`, `EffectTranslation`, `EffectView`, `EngineActivities`, `ExchangedEvents`, `InterpreterWorkflow`, `RunActivities`, `RunActivityCalls`, `RunWorkflow`, `WorkflowMeasures`, `TemporalExecutionEngine`, `UseCases`; testes novos: `InterpreterWorkflowMessagesTest`, `MessageSentTraceTest`, `MessageRoutesTest`, `MessageDeliveryTest`; testes alterados: `EngineActivitiesTest`, `FakeActivities`, `RecordedHistoriesReplayTest`, `SimulationEquivalenceTest`, `WorkflowTracingReplayTest`.
- **`run` (API)**: novos: `FieldValues`, `MessageBody`, `MessageReceiptResponse`, `RunMessagesResource`; alterados: `openapi.yaml`, `README.md`, `serverless.yml`, `FieldValue`, `ResolutionBody`, `RunResponse`, `UseCases`; testes novos: `RunMessagesResourceTest`; testes alterados: `PermissionMatrixTest`, `RunsResourceTest`.
- **`run-persistence`**: novos: `DynamoMessageDestinations`, `DynamoMessageWaits`, `MessageBodies`, `MessageSubscriptionItems`, `PartitionReader`; alterados: `README.md`, `DynamoRuns`, `DynamoSignalSubscribers`, `EventBodies`, `EventMeasures`, `RunItem`, `RunParts`, `RunTable`; testes novos: `DynamoMessageDestinationsTest`, `MessageSubscriptionsPersistenceTest`; testes alterados: `DynamoRunsMetricTest`, `EventBodiesTest`, `RunSamples`.
- **`outbox`**: alterados: `MetricLines`.
- **`contracts`**: novos: `run.message-publication-requested.v1.json`, `run.message-requested.v1.json`, `run.message-sent.v1.json`; alterados: `README.md`, `integration.webhook-event.v1.json`; testes alterados: `check-contracts.spec.ts`; 25 exemplos novos em `examples/`.
- **`integration-core`**: alterados: `FanOutEvent`, `InboundDefinition`, `InboundKind`, `InboundMessage`, `InboundPayload`, `InboundTarget`, `WebhookEvent`; testes novos: `InboundMessagePublicationTest`; testes alterados: `FanOutEventTest`, `ValueTypesTest`.
- **`integration-consumer`**: alterados: `README.md`; testes alterados: `WebhookEnvelopeContractTest`.
- **`integration`**: alterados: `openapi.yaml`, `README.md`, `CreateInboundIntegrationRequest`, `InboundIntegrationResponse`; testes alterados: `InboundIntegrationsResourceTest`.
- **Terraform**: alterados: `main.tf`, `grafana-dashboard-runs.json`; testes alterados: `observability_stack.tftest.hcl`.
- **`docs`**: alterados: `0040-topologia-de-mensagens-da-execucao.md`, `0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md`, `0048-servico-de-integracoes-webhooks-e-entrada-externa.md`, `0057-eventos-mensagens-sinais-erros-e-escalacoes.md`, `observabilidade-de-recurso-novo.md`, `reprocessar-dlq-e-falhas-de-lote.md`.

# F3 (issue #181), camada de execução: retorno

Nada foi compilado, formatado nem testado (proibido nesta tarefa). Sem commit, sem push.
Caminhos relativos a ``.
Abreviações: `RC` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`, `RW` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`, `RP` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`, `IC` = `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`.

## Decisões (registrar no relatório da entrega; não editei `plans/`)

1. **Onde ficam as inscrições**
   - Opções: A) no agregado `ProcessRun` (`SignalListening`), gravadas na mesma transação da execução; B) porta própria gravada por atividade à parte; C) fatos Subscribed/Unsubscribed.
   - Escolhida: A. Por quê: atômico, e encerramento, cancelamento e migração limpam sozinhos porque todos passam por `DynamoRuns.save`. B não é atômica; C polui linha do tempo e outbox.
   - Fonte: `RP/DynamoRuns.java` (`create`/`save`), modelo `RP/ChildItems.java`; desenho D27 (chave `WS#<w>#SUB#signal#<nome>`).
2. **Escuta por conjunto completo, e não por Opened/Closed**
   - Opções: A) o workflow compara `RunSubscriptions.of(plan, state)` com o último enviado e projeta o conjunto inteiro quando muda; B) traduzir `SubscriptionOpened/Closed`.
   - Escolhida: A. Por quê: não depende de todos os caminhos de fechamento emitirem `Closed`, e a gravação sai por diferença. `ProjectRunEffects` grava mesmo sem fatos quando a escuta muda (`RunWrites.save` pularia).
3. **Fatos**
   - `run.signal-thrown.v1` (com esquema, vai ao barramento) e `run.signal-caught.v1` (só outbox e linha do tempo, sem valores). Opção descartada: levar os valores também no capturado (dado repetido).
4. **Marcador `bpmn-signals`** (`InterpreterWorkflow`): consultado só quando há lançamento, captura ou escuta, como `bpmn-escalations`. A constante `signals` já existia para a espera da API.
5. **Entrega ao workflow**
   - Opções: A) um sinal Temporal `signalBroadcast(deliveryId, name, values)` por instância; B) um update por ativação (texto do desenho 4.5).
   - Escolhida: A, **divergência do desenho**. Por quê: na reentrega, B aplicaria o mesmo sinal a uma espera aberta depois; A deduplica por `deliveryId` e usa o retrato das ativações no momento da entrega, da mais interna para a mais externa (`SignalTargets`). Segue o padrão de `milestoneAnswered`. Perde: o chamador não recebe a recusa (que é descarte normal).
6. **Portas novas** `SignalSubscribers` e `SignalDelivery`, sem método novo em `ExecutionEngine` (tem vários fakes). `BroadcastSignal` exclui quem lançou, entrega com concorrência 8 e falha o comando inteiro se uma entrega falhar (reentrega; a repetição é ignorada).
7. **`deliveryId`**: `eventId` no sinal lançado; `integrationId:senderKey` no publicado, igual ao sinal externo existente. Ressalva: passada a janela de 7 dias, a mesma chave é aceita de novo pela integração, mas uma execução que já a recebeu a ignora.
8. **Integração**: tipo `PUBLISH_SIGNAL`, sem quadro nem coluna; carga `signalName` (até 500) e `values` opcional nas formas que o worker lê (`MessageBody.values`), **sem referência de arquivo** (quem está de fora não a tem). `values` é componente separado em `InboundPayload`/`InboundMessage`, com construtor de compatibilidade. Descartado: trocar `Map<String,String>` por `Map<String,Object>`.
9. **IAM** (necessário pelo desenho da decisão 1, não previsto no plano): `dynamodb:DeleteItem` na função HTTP (`apps/backend/run/serverless.yml`, porque o cancelamento pela API apaga inscrições) e no `run-worker` (`infra/terraform/envs/local/services/services.auto.tfvars`).
10. Sem tabela, índice ou fila nova. Sem dependência nova.

## Requisitos da F3 na minha camada

| Requisito                                 | Feito                                                                                                      | Onde                                                                                                                     |
| ----------------------------------------- | ---------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------ |
| 10:10-007 gatilho publicado               | Difusão por publicação no workspace. Pelo D33 (recomendada A), só fica atendido com a parte 17 (conversas) | `RC/application/service/BroadcastSignal.java`, `RW/adapters/in/queue/SignalThrownRoute.java`                             |
| 10:10-009 sinal como gatilho              | Gatilho de captura intermediária e de borda. O início por sinal é da parte 3 (desenho, linha 587)          | idem, `InterpreterWorkflow.receive`                                                                                      |
| 10:10-219 evento intermediário com sinal  | Lançar, esperar e receber entre instâncias                                                                 | `InterpreterWorkflow`, `RunWorkflow.signalBroadcast`                                                                     |
| 10:10-220 sem alvo específico             | Todas as inscritas no nome, mais as de qualquer sinal                                                      | `RP/DynamoSignalSubscribers.java`, `RP/SignalSubscriptionItems.java`                                                     |
| 10:10-221 envio e recebimento por posição | A execução entrega por qualquer posição que o interpretador inscreve; a validação por posição é do núcleo  | `RW/adapters/in/engine/SignalTargets.java`                                                                               |
| 10:10-222 sinal x erro                    | O erro segue só dentro da hierarquia; o sinal atravessa instâncias                                         | `SignalThrownRoute`                                                                                                      |
| 11:11-071 SignalEventDefinition           | Fatos, linha do tempo, contratos e entrada externa                                                         | `RC/domain/model/RunFact.java`, `RP/EventBodies.java`, `packages/contracts/schemas/`, `IC/domain/model/InboundKind.java` |
| 11:11-072 signalRef                       | A inscrição usa o nome que o interpretador resolve; sem `signalRef`, pega qualquer sinal                   | `RC/domain/model/SignalSubscription.java`                                                                                |

## Arquivos alterados (só os meus)

- `apps/backend/run/core`: `domain/model/{SignalSubscription,SignalListening,SignalBroadcast}.java` (novos), `ProcessRun`, `InterpreterEffect`, `RunFact`; `domain/port/out/{SignalSubscribers,SignalDelivery}.java` (novos); `application/service/{BroadcastSignal (novo),ProjectRunEffects}.java`; testFixtures `InMemoryRuns`; testes `BroadcastSignalTest`, `ProcessRunSignalEventsTest` (novos), `ProjectRunEffectsTest`.
- `packages/run-persistence`: `SignalSubscriptionItems`, `DynamoSignalSubscribers` (novos), `DynamoRuns`, `RunItem`, `RunParts`, `RunTable`, `EventBodies`; testes `SignalSubscriptionsPersistenceTest` (novo), `EventBodiesTest`, `RunSamples`.
- `apps/backend/run/worker`: `InterpreterWorkflow`, `RunWorkflow`, `EffectView`, `EffectViews`, `EffectTranslation`, `SignalTargets` (novo), `TemporalExecutionEngine`, `UseCases`, `SignalThrownRoute` e `SignalPublicationRequestedRoute` (novos); testes `InterpreterWorkflowSignalEventsTest`, `SignalBroadcastRoutesTest`, `SignalDeliveryTest` (novos), `EngineActivitiesTest`; `README.md`.
- `apps/backend/run`: `README.md`, `serverless.yml`.
- `apps/backend/integration`: `InboundKind`, `InboundPayload`, `InboundMessage`, `InboundDefinition`, `CreateInboundIntegrationRequest`, `openapi/openapi.yaml`, `README.md`; teste `InboundSignalPublicationTest` (novo).
- `packages/integration-persistence`: `JsonText`, `DynamoInboundAcceptances`; teste `JsonTextValuesTest` (novo).
- `packages/contracts`: 2 esquemas, 14 exemplos, `src/check-contracts.spec.ts` (23 esquemas, 298 exemplos, lista de caminhos), `README.md`.
- `infra/terraform`: `envs/local/data/main.tf` (2 linhas em `message_destinations`), `envs/local/services/services.auto.tfvars`.

A árvore também tem mudanças de outro agente em `packages/process-graph` (`CaughtByCaller`, `RunErrors`, `RunHandlers`, `RunLevel`) e em `plans/`: não são minhas, e compilar os meus projetos depende delas estarem íntegras.

## Não testado e pendências para quem orquestra

- Nada compilado. Rodar `spotlessApply` (há linhas acima de 80 colunas e formatação à mão), `testClasses` e `test` de `run-core`, `run-persistence`, `run-worker`, `run`, `integration-core`, `integration`, `integration-persistence`; o teste do `contracts`; `terraform fmt`; `pnpm format:check` (tabelas dos README).
- Histórico gravado dos sinais **não gerado**: comando novo no `apps/backend/run/worker/README.md` (`InterpreterWorkflowSignalEventsTest.theInterruptingBoundaryCatchesTheBroadcastSignal`). Depois, pôr o nome em `HISTORIES` e `CURRENT_SHAPE` do `RecordedHistoriesReplayTest`. O desenho chama o arquivo de `signal-broadcast.json`: conferir o nome que a gravação produz (não conferido).
- Sem teste: paginação real no Floci, `DeleteItem` nas roles, limite de tamanho da política da fila `run-inbox` com 2 ARNs a mais (não conferido), terraform test.
- Cobertura acima de 90% não medida.

## Riscos

- Sem proteção contra laço de sinais entre processos.
- `values` grande pode passar do limite de 256 KB do barramento (sinal lançado pelo processo não tem limite próprio).
- Sinal lançado com a execução parada no portão de pausa só é difundido na retomada; cancelando na pausa, ele se perde.
- A lista de inscritos é lida inteira na memória antes da entrega.

## O que o painel precisa saber

- Integração de entrada: novo `kind` `PUBLISH_SIGNAL`, sem `target` (o servidor recusa com o campo `target`: "Publicar sinal não aceita quadro nem coluna."). Rótulo a criar; `inbound-target-fields.tsx` e `inbound-draft.ts`.
- Evento de entrada: `{"signalName": "...", "values": {...}}`; nas recepções, o resumo é o nome do sinal.
- Linha do tempo: tipos novos `run.signal-thrown.v1` (`step`, `stepName`, `signalName`, `values`) e `run.signal-caught.v1` (`step`, `stepName`, `exception`, `exceptionName`, `signalName`, `interrupting`).
- A API REST do `run` não mudou: a escuta não é exposta. A etapa retirada por borda de sinal que interrompe sai com o motivo de interrupção já existente.

## Bloqueios

Nenhum.

## Acréscimo: o que a cadeia de chamada captura, passado à execução filha

Escrito no worker; nada compilado nem testado.

### O que foi feito

- `run/worker/.../adapters/in/engine/RunInput.java`: componente `CaughtByCaller caught` (nulo fora de filha e em histórico anterior), construtor de 11 argumentos preservado e `caughtByCaller()` devolvendo `NONE` no nulo.
- `InterpreterWorkflow.java`: `started()` (l.721) usa `plan.asCalled(input.caughtByCaller())`; `startChild` (l.1862-1866) calcula `CaughtByCaller.around(plan, step.step())` e põe na entrada da filha.
- `InterpreterWorkflowErrorsTest.java`: `theFailedActivityOfTheChildReachesTheBoundaryOfTheCall` e `theFailedActivityNobodyCatchesStaysInTheChildAndCanBeRetried`.

### Decisões

- Campo na entrada da filha. Opções: record do núcleo `CaughtByCaller` na `RunInput` (escolhida) ou dois campos soltos. Por quê: a `RunInput` já leva um record do núcleo (`ResumeEntry`) e nenhum `DataConverter` próprio aparece no worker nem nos testes dele (grep sem resultado), então vale o Jackson padrão do SDK.
- Marcador. Opções: marcador novo ou o `bpmn-errors` existente (escolhida, como pedido). O uso do resumo na filha só ocorre com `errorsOn()` (l.720-721). O cálculo na mãe é puro, sem chamada ao Temporal, e só muda o conteúdo da entrada da filha, que o replay não compara (conhecimento do SDK, não conferido por execução). Histórico gravado anterior não tem o campo e vale `NONE`; o que mudaria seria só um histórico gravado com o código da F1 sem este acréscimo, em que a filha propagava sempre. A branch está sem push segundo a nota de continuidade (não conferido por mim), então não há execução assim em uso.
- Retomada por migração (`TemporalExecutionEngine`, l.205-208): não precisa do campo, porque é início sem execução mãe no Temporal (`isChild()` olha o pai do workflow, l.747-749).

### Não conferido

- Ida e volta do `CaughtByCaller` no Jackson (componentes `anyCode` e `codes`; `catches` e `NONE` não são propriedades): só a execução confirma.
- Ordem das projeções nos dois testes novos: deduzida dos testes vizinhos.

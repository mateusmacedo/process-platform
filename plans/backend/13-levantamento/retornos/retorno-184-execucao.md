# Retorno: F6 (#184), execução no `run`

Situação: FINAL (25/12/2026). O código, os testes e a documentação estão escritos. **Nada foi compilado, formatado nem testado**: o pedido proíbe.

## O que quem orquestra faz primeiro

1. Formatar e compilar: `run-core`, `run-persistence`, `run` e `run-worker`.
2. **Gravar a história nova antes do replay.** O `RecordedHistoriesReplayTest` e o `WorkflowTracingReplayTest` já a citam e ficam vermelhos até o arquivo existir:

```bash
RECORD_HISTORIES="$PWD/apps/backend/run/worker/src/test/resources/histories" ./gradlew --no-daemon :run-worker:test --tests '*InterpreterWorkflowContextCorrelationTest.theKeyFollowsTheDataAndTheRetainedMessageReachesTheWaitOfItsValue'
```

3. Rodar os testes dos quatro projetos e o build do `run`, que regenera o `openapi.yaml`. Editei a descrição de um campo à mão, no lugar em que o gerador a escreve no `process` (`answers`); se a ordem sair diferente, vale a gerada.

Abreviações: `RC` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`; `RW` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in`; `RWT` = o mesmo em `src/test`; `RP` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`.

## Entregue, item a item

| Item                 | O que ficou                                                                                                                                                                                                                                                                                                       | Onde                                                                                                                                                                                 | Teste                                                                                                                          |
| -------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ |
| 1. Várias esperas    | A escolha usa `MessageCorrelation.recipients`, e cada espera é chamada, até 8 por vez. O destino guarda quem falta e quem recebeu; a repetição chama só quem falta. A recusa não desfaz as outras, e a mensagem só é guardada quando ninguém recebeu. A falha técnica volta à fila depois de todas serem tentadas | `RC/application/service/PublishMessage.java:201,250,263,283`, `MessageAnswers.java`, `RC/domain/model/MessageDestination.java`, `RP/DynamoMessageDestinations.java:47-51,94,109,127` | `PublishMessageTest`, `MessageDestinationTest`, `DynamoMessageDestinationsTest`                                                |
| 1. Guardada          | Vai à primeira espera que abrir e casar, uma só, e sai da guarda                                                                                                                                                                                                                                                  | `RC/application/service/DeliverRetainedMessages.java:187`                                                                                                                            | `DeliverRetainedMessagesTest`, `InterpreterWorkflowContextCorrelationTest.java:134`                                            |
| 2. Uma linha         | Uma linha e uma medida por mensagem, com a mesma contagem; a ambígua ao lado de predicados sai na mesma linha, em `WARN`                                                                                                                                                                                          | `RW/queue/MessageReport.java:79-98`                                                                                                                                                  | `MessageRoutesTest`: duas esperas, nenhuma, uma, muitas, ambígua ao lado e repetida                                            |
| 3. Inscrição         | `CONTEXT` vai e volta na tabela e no JSON do Temporal; a mudança grava a execução e a inscrição na mesma transação; o início projeta a chave. O código da F5 já servia: só faltava a prova                                                                                                                        | sem mudança de produção                                                                                                                                                              | `CorrelationKeysPersistenceTest.java:161,172`, `CorrelationPayloadsTest`, `InterpreterWorkflowContextCorrelationTest.java:134` |
| 4. Mensagens na fila | `LearnedKeys` saiu. A mensagem nova é conferida contra o estado que as da fila vão deixar, reaplicadas em ordem                                                                                                                                                                                                   | `RW/engine/QueuedMessages.java:43`, `MessageExchange.java:77`, `InterpreterWorkflow.java:654`                                                                                        | `QueuedMessagesTest` e, com duas mensagens na fila, `InterpreterWorkflowContextCorrelationTest.java:179`                       |
| 5. Workflow          | Sem marcador novo (veja "Histórico gravado"); a história nova está nas duas listas                                                                                                                                                                                                                                | `RWT/engine/RecordedHistoriesReplayTest.java:90,104`, `WorkflowTracingReplayTest.java:73`                                                                                            | os dois, depois da gravação                                                                                                    |
| 6. Falha do vínculo  | O comportamento da F5 vale também para a espera aberta que perde o valor: chave sem valor e `WARN` com o nome da propriedade                                                                                                                                                                                      | `RW/engine/MessageExchange.java:230`, sem mudança                                                                                                                                    | `InterpreterWorkflowContextCorrelationTest.java:214,238`                                                                       |
| 7. Contratos         | Só descrição: `correlationKeys[].missing` pode vir preenchido desde o início                                                                                                                                                                                                                                      | `RunResponse.java`, `openapi.yaml`, `run.message-sent.v1.json`, `run.message-publication-requested.v1.json`                                                                          | `RunsResourceTest.showsTheKeyComputedFromTheDataBeforeAndAfterTheDataExist`                                                    |
| 8. Documentação      | READMEs do `run`, do worker, da `run-persistence` e do `contracts`; ADRs 0057, 0019 e 0040                                                                                                                                                                                                                        |                                                                                                                                                                                      |                                                                                                                                |

## Decisões

1. **Como guardar as várias esperas e quem já recebeu.** Opções: `UpdateItem` com conjuntos; um item por espera na partição da mensagem; um item só, regravado por `PutItem` condicional. Escolhida: um item só, regravado uma vez por tentativa. Por quê: a role do `run-worker` só tem `GetItem`, `PutItem`, `DeleteItem`, `ConditionCheckItem` e `Query` na tabela (`infra/terraform/envs/local/services/services.auto.tfvars:74`), e um item por espera esbarraria no limite de 100 ações da transação.
2. **A marca de quem recebeu é otimização.** Quem garante que a repetição não duplica efeito continua sendo o workflow, que reconhece a mensagem pelo `deliveryKey` (`MessageExchange.knows`). A marca evita chamar de novo quem já recebeu.
3. **Forma antiga do item de destino.** Opções: ler as duas formas; só a nova. Escolhida: só a nova. Por quê: `DynamoMessageDestinations.java` não existe em `origin/main` (`git cat-file -e`), então nenhuma versão entregue gravou a forma antiga.
4. **Falha técnica no meio da lista.** Opções: parar na primeira; tentar todas e falhar no fim. Escolhida: tentar todas, gravar as respostas e só então falhar. Por quê: a espera com defeito não segura as outras a cada volta da fila.
5. **A mensagem que volta depois de todas terem recebido.** Opções: contar de novo como entregue; resultado próprio. Escolhida: resultado `repeated`, com zero na medida. Por quê: a repetição deixou de passar pelo workflow, que era quem a registrava, e a rule `observability-delivery` proíbe repetição em silêncio.
6. **Ambígua ao lado de predicados.** Opções: uma segunda linha; a mesma linha em `WARN`, com o motivo. Escolhida: a mesma linha. Por quê: o critério pede uma linha só por mensagem.
7. **Mensagens na fila.** Opções: mesclar as chaves com "a última vale"; reaplicar as mensagens da fila sobre o estado. Escolhida: reaplicar. Por quê: a chave com assinatura é recalculada dos dados a cada passo (`RunFlow.close`), e o ensaio sobre os dados velhos a devolveria ao valor antigo.
8. **Suíte de conformidade da execução.** Não existe uma no `run`: a única é a do `process-graph` (nenhum id de requisito nos testes do `run`). Cada caso da F6 vai mapeado a um teste nomeado, sem estrutura nova.
9. **O que o contrato da leitura diz.** Opções: um campo novo com a origem do valor (dados ou mensagem); só a descrição. Escolhida: só a descrição. Por quê: `RunKeyValue` não guarda a origem (decisão 7 do núcleo, `retorno-184-nucleo.md:25`), e mudá-lo é do núcleo. O painel sabe quais chaves têm assinatura pelas `declarations` da versão.
10. **Exemplo novo em `packages/contracts`.** O pedido prevê exemplo para campo novo. Nenhum campo mudou, então não há exemplo novo.
11. **O que entra na conta da fila.** Opções: só as mensagens; também decisão, sinal e resultado de atividade. Escolhida: só as mensagens. Por quê: é o que o validador já conferia na F5. O limite está no ADR 0057 e em "Limites".
12. **Marcador de versão.** Opções: criar um; não criar. Escolhida: não criar. Por quê: nenhum comando do histórico mudou (abaixo).

## Requisitos da F6 nesta camada

Os 12 casos de conformidade têm prova no núcleo (`ContextCorrelationCases`). Nesta camada:

| Caso                            | Prova na execução                                                                                                                                                                                                     |
| ------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 02:02-079                       | `PublishMessageTest.theMessageThatMeetsEveryPredicateIsDelivered` e `theMessageThatMissesOneOfThePredicatesIsNotDelivered`                                                                                            |
| 02:02-090                       | `InterpreterWorkflowContextCorrelationTest.theKeyFollowsTheDataAndTheRetainedMessageReachesTheWaitOfItsValue`                                                                                                         |
| 02:02-093, 02:02-127, 02:02-128 | O mesmo teste (a borda muda o dado com a espera aberta), `theQueuedMessageThatChangesTheDataCountsForTheNextOne` e, na tabela, `CorrelationKeysPersistenceTest.theDataThatChangeTheKeyWriteTheSubscriptionWithTheRun` |
| 02:02-126                       | O mesmo teste do 02:02-090: a primeira projeção já traz a chave, sem valor. O caso da chave que já nasce com valor só tem prova no núcleo                                                                             |
| 07:07-237                       | `PublishMessageTest.everyWaitWhosePredicateMatchesReceivesTheMessage`, `theTwoWaitsOfTheSameRunReceiveTheMessage` e `MessageRoutesTest.theMessageThatTwoPredicatesTakeIsOneLineWithTheCount`                          |
| 08:08-197                       | Os mesmos do 07:07-237, com uma terceira espera de outro valor, que não recebe                                                                                                                                        |
| 02:02-118, 02:02-119            | Só no núcleo: a execução guarda e transporta o conjunto de valores sem olhar quantos são                                                                                                                              |
| 10:10-325                       | Só no núcleo: a entrega trata a borda e a tarefa como a mesma ativação. A borda do teste do workflow não tem chave                                                                                                    |
| 11:11-153                       | Só no núcleo, e **não atendido** por inteiro: o gatilho do subprocesso de evento é da parte 11 (`retorno-184-nucleo.md:160`)                                                                                          |

Os demais requisitos (02:02-091, 092, 115 a 117, 120 a 125 e 04:04-144) são de declaração, validação e tela; a execução não tem o que fazer neles.

## Critério de aceite de observabilidade

| Critério                                                                                             | Situação                                                                                                                                                                                                 |
| ---------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Uma linha só com a contagem, e o mesmo número em `MessageDeliveries`, com duas esperas e com nenhuma | Escrito: `MessageRoutesTest.theMessageThatTwoPredicatesTakeIsOneLineWithTheCount` e `theMessageThatNoPredicateTakesIsOneLineWithZero`                                                                    |
| O valor da chave não vai para log                                                                    | Escrito: `MessageRoutesTest` procura o valor secreto na linha e na medida, e `assertNoValueIn` (`InterpreterWorkflowContextCorrelationTest.java:119`) o procura em todas as linhas e medidas do workflow |
| A falha da expressão do vínculo tem linha com o nome da propriedade                                  | Escrito: os dois testes do item 6                                                                                                                                                                        |
| `correlation-context.json` nas duas listas de replay                                                 | Nas listas; **falta gravar o arquivo**                                                                                                                                                                   |
| Sinais vistos na pilha local                                                                         | Falta: é da conferência final da entrega                                                                                                                                                                 |

## Linhas de log e medidas

| O quê                                                      | Mudança                                                                                                                                                                                                                                                                                                                               |
| ---------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Mensagem do processo consumida` (`MessageReport.java:79`) | `receberam=` conta as esperas alcançadas. Com duas ou mais, `execução=` e `ativação=` saem `null` e entram os 5 primeiros `destinos=[r-2/token-1, …]`. Por predicado, entra `predicados=[<nomes das chaves>]`. Com a ambígua ao lado, `WARN` com `motivo=message_ambiguous`, as candidatas, as execuções, as chaves e as propriedades |
| `MessageDeliveries` (`MessageReport.java:87`)              | O valor passa de 1 quando várias recebem. Resultado novo `repeated`, com zero: todas já a tinham recebido                                                                                                                                                                                                                             |
| `Chave de correlação sem valor`                            | Texto igual; sai também quando a espera aberta perde o valor                                                                                                                                                                                                                                                                          |

O recálculo da chave não tem linha, como o desenho pede. O `repeated` muda a F5: a repetição contava de novo como `delivered`.

## Histórico gravado

Nenhum comando novo: as chaves e as inscrições vão na mesma atividade `project`, e a busca da guardada já estava atrás do `bpmn-correlation`. O que mudou no validador do update não vai para o histórico. Em `messages.json` e `correlation.json` nunca há mais de uma mensagem na fila, então o ensaio novo não muda o replay deles (conferido pela leitura dos JSON, e não pelo replay). `bpmn-messages` e `bpmn-correlation` não existem em `origin/main`: não há execução entregue que use mensagens.

O item de destino na tabela mudou de forma (`pendingWaits` e `receivedWaits`). Um ambiente local que já rodou esta branch pode ter itens da forma antiga, que o código novo não lê.

## O que o painel e o BFF precisam saber

- `correlationKeys` traz a chave calculada pelos dados **desde o início** da execução. Sem o dado, `values` vem `{}` e `missing`, com os nomes das propriedades. Depois ela muda de valor sozinha: não a trate como fixa.
- A leitura não diz a origem do valor. A chave é calculada quando a versão tem uma `correlationSubscription` para ela.
- A espera de mensagem continua sem as chaves: a tela mostra as da execução.
- Com a chave sem valor, a mensagem mandada pela tela à ativação ainda é aceita.
- Nenhuma rota, campo, código ou permissão mudou.

## Texto pronto para fora da minha lista

`docs/guides/observabilidade-de-recurso-novo.md:117`, coluna da origem:

```text
[MessageReport.java:87](../../apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/queue/MessageReport.java#L87) (`metrics.count(MetricLines.MESSAGE_DELIVERIES, outcome.received(),`), a cada mensagem consumida; o valor é o número de esperas que receberam: 0 quando nenhuma, e mais de 1 quando a chave vem dos dados do processo
```

`docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md:25`, no lugar de "voltam à mesma espera: o worker grava a escolhida antes de entregar (`WS#<workspaceId>#MESSAGE#<messageId>`, 30 dias)":

```text
voltam só às esperas que ainda não a receberam: o worker grava as escolhidas antes de entregar e, depois, as que receberam (`WS#<workspaceId>#MESSAGE#<messageId>`, 30 dias)
```

E, no mesmo item, depois de "o motivo `repeated`": "; quando todas já a tinham recebido, a mensagem nem chega às execuções, e a linha `Mensagem do processo consumida` sai com `resultado=repeated`".

`infra/terraform/modules/observability-stack/config/grafana-dashboard-runs.json:295`, a descrição do gráfico "Mensagens por resultado", que conta linhas e continua certo:

```text
Uma contagem por mensagem consumida: delivered e mismatched têm ao menos uma espera que recebeu; repeated já tinha chegado a todas; retained ficou guardada até alguém a esperar; ambiguous, correlation_mismatch, key_not_extracted e not_waiting não têm nenhuma.
```

Sugestão, sem ela nada fica errado: um gráfico com a soma do valor de `MessageDeliveries` por `messageName`, para ver a mensagem que aciona execuções demais.

## Limites

- Decisão, sinal ou resultado de atividade que esperam na fila não entram no ensaio. Se mudarem a chave, a mensagem já aceita é recusada na hora de aplicar, com `run.message-rejected.v1`, e não volta a ser guardada.
- A retomada e a migração recalculam a chave no núcleo (`aResumedRunRecomputesTheKeyFromTheDataItBrings`); não escrevi teste disso no worker.
- O ADR 0057 já descreve a correlação por contexto e por predicado como implementada. A tela das assinaturas é de outra camada: os dois precisam entrar juntos na `main`.

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless, Sonar e replay. Fiz só checagem de texto por script: imports sem uso, tipos sem import e linhas acima de 80 colunas.
- A condição de escrita do destino, que compara o texto JSON gravado, só foi exercitada em teste escrito com cliente simulado. Falta o DynamoDB do Floci.
- Os valores esperados nos testes vêm da leitura do código.

## Arquivos

- `run-core`, produção: `PublishMessage`, `DeliverRetainedMessages`, `MessageAnswers` (novo), `MessageDestination` (novo), `MessageResult`, `MessageDestinations`.
- `run-core`, testes: `PublishMessageTest`, `DeliverRetainedMessagesTest`, `MessageDestinationTest` (novo), `InMemoryMessageDestinations`, `CorrelationSamples`.
- `run-worker`, produção: `QueuedMessages` (novo), `MessageExchange`, `InterpreterWorkflow`, `MessageReport`, `MessageRequestedRoute`, `README.md`; `LearnedKeys` removido.
- `run-worker`, testes: `InterpreterWorkflowContextCorrelationTest`, `QueuedMessagesTest`, `CorrelationPayloadsTest` e `SubscribedRuns` (novos), `CapturedMeasures`, `RecordedHistoriesReplayTest`, `WorkflowTracingReplayTest`, `MessageRoutesTest`; `LearnedKeysTest` removido.
- `run`: `RunResponse`, `RunsResourceTest`, `openapi/openapi.yaml`, `README.md`.
- `run-persistence`: `DynamoMessageDestinations`, `DynamoMessageDestinationsTest`, `CorrelationKeysPersistenceTest`, `README.md`.
- `contracts`: `run.message-sent.v1.json` e `run.message-publication-requested.v1.json` (só a descrição), `README.md`.
- ADRs 0019, 0040 e 0057.

Os dois removidos foram para a lixeira e estão no git. Os três arquivos novos de `packages/process-graph` (`InterfaceDeclaration`, `OperationDeclaration` e `OperationRefs`) e as outras mudanças desse projeto não são meus.

## Bloqueios

Nenhum. Nenhuma dependência nova.

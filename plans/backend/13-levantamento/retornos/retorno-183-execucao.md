# F5 (issue #183), execução da correlação por chave: retorno

Situação: FINAL

Os oito itens do pedido estão escritos, com teste. Nada foi compilado, formatado nem testado, e nada tem commit. Os números de linha são os de antes do Spotless.

Abreviações: `C` = `apps/backend/run/core/src/main/java/dev/processplatform/run/core`; `E` = `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine`; `Q` = o mesmo com `in/queue`; `O` = o mesmo com `out/engine`; `P` = `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`; `A` = `apps/backend/run/src/main/java/dev/processplatform/run/adapters/in/rest`.

## Antes de validar

1. **`correlation.json` não existe.** O nome já está nas duas listas de replay e no `CURRENT_SHAPE` do `RecordedHistoriesReplayTest`; os testes falham até ele ser gravado. O comando está no README do worker: `RECORD_HISTORIES` com `--tests '*InterpreterWorkflowCorrelationTest.theRetainedMessageOfTheSameKeyReachesTheWaitThatOpens'`.
2. **OpenAPI do `run`** escrito à mão (`correlationKeys` e `RunCorrelationKey`). O gerado prevalece.
3. **Guia de observabilidade**: as 322 citações com trecho conferem com o arquivo de hoje. Se o `spotlessApply` mudar linhas, elas precisam de nova conferência.

## O que foi entregue

| Item                            | O que foi feito                                                                                                                                                  | Onde                                                                                                                                                                                                                |
| ------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Entrega pelas chaves         | o destino gravado vem primeiro; sem ele, `MessageCorrelation.choose` escolhe entre as inscrições; a espera que recusa libera o destino                           | `C/application/service/PublishMessage.java:146`, `:165`, `:185`, `:205`                                                                                                                                             |
| 2. Inscrições com os valores    | cada inscrição leva o critério de cada chave e o dono do valor, e é regravada quando ele muda, sem apagar e criar no mesmo item                                  | `C/domain/model/AwaitedKey.java`, `C/domain/model/MessageListening.java:78`, `:91`; `P/MessageSubscriptionItems.java:55`, `:88`; `P/CorrelationEntries.java`                                                        |
| 3. Retenção                     | guardar, entregar ao abrir a espera e registrar a que venceu                                                                                                     | `C/application/service/PublishMessage.java:246`, `DeliverRetainedMessages.java:123`, `ExpireRetainedMessages.java:31`; `P/DynamoRetainedMessages.java`; `E/MessageExpiryCheck.java`; `O/MessageExpirySchedule.java` |
| 4. Workflow                     | marcador `bpmn-correlation`, consultado só com chave ou espera nova; a chave de uma mensagem na fila já conta para a seguinte                                    | `E/InterpreterWorkflow.java:348`, `:650`, `:903`, `:2725`; `E/MessageExchange.java:97`, `:207`, `:285`, `:305`; `E/LearnedKeys.java:38`                                                                             |
| 5. Leitura, contrato e migração | `correlationKeys` na execução; `retention` opcional em `run.message-sent.v1`, com 2 exemplos (327 no total); as chaves na entrada de retomada                    | `A/RunResponse.java:167`; `packages/contracts/schemas/run.message-sent.v1.json`; `C/domain/model/RunMigrationAnalyzer.java:263`; `P/MigrationVerdicts.java:35`                                                      |
| 6. Observabilidade              | seção própria, abaixo                                                                                                                                            |                                                                                                                                                                                                                     |
| 7. Documentação                 | READMEs do `run`, do worker, da persistência, dos contratos e da integração; ADRs 0019, 0029, 0040, 0043, 0048 e 0057; runbook da DLQ; guia (medidas e citações) | `docs/` e cada projeto                                                                                                                                                                                              |
| 8. Testes                       | lista no fim                                                                                                                                                     |                                                                                                                                                                                                                     |

Nenhuma operação HTTP nova: o `serverless.yml` e a matriz de permissões não mudaram.

O núcleo apontou só o `RunMigrationAnalyzer` na migração. Havia um segundo ponto: o `MigrationVerdicts` grava a entrada de retomada em forma própria e descartaria as chaves. Os dois foram corrigidos.

## Decisões

| #   | Questão                                          | Opções                                                                                                                         | Escolhida                                                                                  | Por quê e fonte                                                                                                                                                         |
| --- | ------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Quem entrega a guardada quando a espera abre     | a atividade `project`; uma atividade própria que devolve a mensagem ao workflow; uma atividade própria que entrega pelo update | a última (`deliverRetained`)                                                               | a repetição e a recusa ficam no caminho que já existe, e a falha não repete a projeção                                                                                  |
| 2   | A mensagem é guardada enquanto a espera abre     | aceitar a perda; ler de novo                                                                                                   | quem entrega guarda e lê as esperas de novo; quem abre grava a inscrição e lê as guardadas | um dos dois lados sempre vê o outro; o destino gravado decide quando os dois se veem                                                                                    |
| 3   | A espera escolhida recusa a mensagem             | sair como na F4; liberar e guardar                                                                                             | liberar o destino e guardar, se há prazo                                                   | é o mesmo resultado de ela ter chegado um instante depois (D18). A que volta da fila para uma execução encerrada fica como na F4, porque não se sabe se já foi aplicada |
| 4   | Chave que uma mensagem na fila vai preencher     | conferir só o estado; contar a fila                                                                                            | contar a fila (`LearnedKeys`)                                                              | sem isso, a segunda com outro valor seria aceita e depois recusada, quando já não dá para guardá-la                                                                     |
| 5   | Depois de uma guardada preencher uma chave livre | seguir entregando; parar                                                                                                       | parar nas esperas com essa chave; o workflow pede de novo ao projetar o valor              | as seguintes seriam conferidas contra uma chave que já não é livre                                                                                                      |
| 6   | De quando conta o prazo                          | do envio; da primeira vez em que foi guardada                                                                                  | a segunda                                                                                  | `MessageRetention.expiresAt` recebe o instante de quem guarda. A reprocessada da DLQ depois de vencer é guardada de novo; está no runbook                               |
| 7   | Chave do item guardado                           | por ordem de chegada; pelo `messageId`                                                                                         | pelo `messageId`, com a ordem posta na leitura                                             | a repetição não cria um segundo item, e o casamento lê a partição do nome inteira                                                                                       |
| 8   | Índice do vencimento                             | índice novo; `gsi4` com partição global                                                                                        | `gsi4`, em `MESSAGES#RETAINED`                                                             | é o precedente de `MIGRATIONS#OPEN` (`P/RunTable.java`), e o desenho não admite índice novo. O worker já tem `Query` no índice (`services.auto.tfvars:74-79`)           |
| 9   | Intervalo, tamanho da rodada e folga do TTL      | 5 min, como o reconciliador; 1 min                                                                                             | 1 min, 200 por rodada, TTL 7 dias depois                                                   | o menor prazo é 1 minuto, e o aviso não deve atrasar mais que isso                                                                                                      |
| 10  | Terceira agenda igual às outras duas             | copiar; extrair                                                                                                                | extrair `O/SystemSchedule.java`, usado pelas três                                          | a cópia repetiria um terceiro bloco igual, e o Sonar cobra no máximo 3% de duplicação. O texto do log de registro mudou de forma                                        |
| 11  | Uma linha ou duas por mensagem consumida         | linha própria para cada resultado; a mesma linha com nível e detalhe                                                           | a mesma                                                                                    | mantém a busca da F4. Ambígua, divergente e sem chave saem em `WARN`                                                                                                    |
| 12  | Aviso repetido quando a execução recusa          | avisar nos dois lados; num só                                                                                                  | só o workflow avisa; a rota fica em `INFO`                                                 | "a rota ou o workflow, conforme quem recusar" (seção 4.11 do desenho)                                                                                                   |
| 13  | Nome do resultado da ambígua                     | `message_ambiguous`; manter `ambiguous`                                                                                        | manter, com `motivo=message_ambiguous` na linha                                            | o painel e a F4 já usam `ambiguous`, e o item 6 do pedido também                                                                                                        |
| 14  | Medida da que venceu                             | reusar `MessageDiscarded`; própria                                                                                             | `MessageExpired`                                                                           | `MessageDiscarded` é do workflow, e aqui não há execução                                                                                                                |
| 15  | Chaves na leitura                                | com o nome; só o id                                                                                                            | só o id, com os nomes do que falta                                                         | o núcleo definiu que a tela tira o nome das definições                                                                                                                  |
| 16  | `CorrelationUpdated`                             | fato na linha do tempo; nada                                                                                                   | nada                                                                                       | o desenho diz que a tela mostra a chave da execução                                                                                                                     |
| 17  | Webhook `message.sent`                           | tirar o `retention`; deixar                                                                                                    | deixar                                                                                     | o `data` é o corpo do evento como o barramento o publicou                                                                                                               |

## Requisitos da F5 nesta camada

| Requisito                             | Feito                                                                       | Onde                                                   |
| ------------------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------ |
| 01:01-036, 02:02-073 a 076, 05:05-005 | a mensagem acha a execução pelo dado de negócio                             | `C/application/service/PublishMessage.java:165`        |
| 02:02-078                             | a inscrição é regravada quando a chave muda                                 | `C/domain/model/MessageListening.java:78`              |
| 02:02-083                             | a que não traz a chave não é entregue nem guardada, com aviso               | `Q/MessageReport.java:85`, `E/MessageExchange.java:97` |
| 02:02-085, 088, 105, 107, 129         | o valor aprendido no envio ou no recebimento é projetado                    | `E/MessageExchange.java:285`                           |
| 02:02-087, 104, 106                   | a divergência é recusada e registrada                                       | `E/MessageExchange.java:207`, `:243`                   |
| 02:02-103, 05:05-077, 079, 080        | a carga enviada segue em `run.message-sent.v1` e é casada em outra execução | `P/MessageBodies.java:65`                              |
| 07:07-236, 08:08-196                  | no máximo uma recebe                                                        | `C/application/service/PublishMessage.java:165`        |

Os demais requisitos da fatia são do núcleo e da tela. O 10:10-006 ainda depende da parte 13, e o 02:02-081 (por contexto), da F6.

## Critério de aceite de observabilidade

| Item                                                                                                     | Situação                                                                                                 | Prova                                                                                                                                                                                                            |
| -------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A que vence deixa `WARN` com nome, `messageId` e desde quando                                            | escrito                                                                                                  | `E/MessageExpiryCheck.java:63`; `MessageExpiryCheckTest`                                                                                                                                                         |
| Guardar e entregar a guardada: uma linha `INFO` cada; a segunda com o tempo e com `MessageRetentionTime` | escrito                                                                                                  | `Q/MessageReport.java:71`, `E/RetainedDeliveries.java:76`, `:81`; `MessageRoutesTest.theMessageWithoutAWaitIsRetainedUntilTheDeclaredExpiry`, `RetainedDeliveriesTest`                                           |
| Ambígua e divergente em `WARN`, com contagem ou execução e nome da chave, e em `MessageDeliveries`       | escrito                                                                                                  | `Q/MessageReport.java:104`; `MessageRoutesTest`, `InterpreterWorkflowCorrelationTest`                                                                                                                            |
| Nenhum valor de chave em linha ou medida                                                                 | escrito                                                                                                  | `MessageRoutesTest`, `InterpreterWorkflowCorrelationTest`, `RetainedDeliveriesTest` e `MessageExpiryCheckTest` procuram o valor nas linhas e medidas que cada um captura. Não há um teste único de ponta a ponta |
| Extração que falha: comportamento e linha com a propriedade, sem valor                                   | escrito                                                                                                  | `theMessageWithoutADeclaredKeyIsWarnedWithTheProperty`, `theKeyWithoutAValueIsWarnedAndProjectedWithTheNameOfTheProperty`                                                                                        |
| `correlation.json` nas duas listas; painel com o tempo guardado                                          | nas listas, **falta gravar o arquivo**; quadros 10 e 11 escritos, **falta conferir a consulta na pilha** | `grafana-dashboard-runs.json:370`, `:408`; `observability_stack.tftest.hcl`                                                                                                                                      |

### Linhas e medidas novas

| Nível            | Começo da linha                                             | Quando sai                                                                                        | Campos                                                                                                |
| ---------------- | ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| `INFO` ou `WARN` | `Mensagem do processo consumida:` (da F4)                   | cada mensagem nas três rotas; `WARN` na ambígua, na divergente e na sem chave decididas pela rota | os da F4 e, no fim, `vence` ou `motivo`, `candidatas`, `execuções` (até 5), `chaves` e `propriedades` |
| `INFO`           | `Mensagem guardada entregue à espera que abriu:`            | a guardada chega a uma espera                                                                     | run, ativação, mensagem, messageId, guardada, operação                                                |
| `WARN`           | `Mensagem guardada venceu sem ninguém a esperar;`           | a rodada apaga a vencida                                                                          | workspace, mensagem, messageId, desde, venceu, remetente, eventId                                     |
| `WARN`           | `Mensagem recusada pela correlação; nada muda`              | a execução recusa pelas chaves                                                                    | run, ativação, mensagem, messageId, motivo, recusa (a frase com os nomes), operação                   |
| `WARN`           | `Mensagem enviada com outro valor numa chave de correlação` | envio divergente                                                                                  | run, etapa, mensagem, chaves, operação                                                                |
| `WARN`           | `Chave de correlação sem valor;`                            | extração que falha no envio ou na espera que abre                                                 | run, etapa, mensagem, propriedades, operação                                                          |

| Medida                 | Valor                                                                               | Propriedades                 |
| ---------------------- | ----------------------------------------------------------------------------------- | ---------------------------- |
| `MessageDeliveries`    | a da F4, com os resultados `retained`, `correlation_mismatch` e `key_not_extracted` | as da F4                     |
| `MessageDiscarded`     | a da F4, com os motivos `correlation_mismatch` e `key_not_extracted`                | as da F4                     |
| `MessageRetentionTime` | milissegundos guardada                                                              | `messageName`, `workspaceId` |
| `MessageExpired`       | 1                                                                                   | `messageName`, `workspaceId` |

## Histórico gravado

Nenhum JSON existente mudou. As chamadas novas estão atrás do `bpmn-correlation`, que o `messages.json` não tem: no replay dele, nada é projetado nem procurado. Isso vem da leitura do código; só o replay confirma.

## Ponto de extensão da F6

- **Predicado**: `PublishMessage.choose` (`:165`) é onde a escolha que devolve várias esperas entra, ao lado de `MessageCorrelation.choose`. O destino gravado guarda uma espera só e terá de aceitar várias.
- **Contexto**: nada a fazer na entrega. Quando `RunState.keys` mudar pelos dados, a projeção leva as chaves, a inscrição é regravada e as guardadas são procuradas de novo.
- **Dono**: `AwaitedKey` e `RunKeyValue` já o levam até a tabela.

## O que o painel e o BFF precisam saber

- **Rotas**: nenhuma nova. `POST .../runs/{runId}/messages` não mudou, nem as recusas HTTP.
- **Leitura da execução**: `correlationKeys[]`, sempre presente. Com `missing` preenchido, a chave não tem valor, e a execução só recebe a mensagem endereçada.

```json
[
  { "key": "key-pedido", "values": { "prop-numero": 7 }, "missing": [] },
  { "key": "key-loja", "values": {}, "missing": ["Código da loja"] }
]
```

- **Linha do tempo**: nenhum fato novo. `run.message-rejected.v1` ganha dois valores em `reason`, que precisam de texto: `correlation_mismatch` e `key_not_extracted`. `run.message-sent.v1` ganha `retention`, opcional.
- **Integração**: nada muda no pedido de `PUBLISH_MESSAGE`.

## Limites conhecidos

- A mensagem já aceita que encontra a espera fechada, ou a chave preenchida por um envio, sai como `run.message-rejected.v1` e não volta a ser guardada, como na F4.
- Numa corrida de três (a escolhida recusa enquanto outra espera abre), a mensagem pode ficar guardada até a próxima espera do nome, ou vencer com o aviso.
- A gravação que regrava muitas inscrições conta para o limite de 100 ações da `TransactWriteItems`.
- As guardadas de um workspace excluído ficam até vencer.

## Não testado nem conferido

- Compilação, testes, cobertura, Spotless, `terraform fmt` e `test`, replay, Sonar e o limite de 20 dependências do `InterpreterWorkflow` (não acrescentei tipo do pacote a ele).
- A ida e volta dos tipos do núcleo (`RunKeyCriterion`, `RunKeyValue`) pelo Jackson do Temporal: o teste do workflow passa por ela, sem execução.
- Um update ao próprio workflow de dentro de uma atividade dele, no servidor de teste e no real.
- As consultas novas do painel na pilha local.
- O que conferi foi texto: imports e chaves por script, JSON e YAML que abrem, tabelas alinhadas por script, e os três `check-*` de `tools/ai`, que passam.

## Bloqueios

Nenhum. Nenhuma dependência nova, e o núcleo não precisou de mudança.

Fora da minha lista: o comentário da tabela do `run` em `infra/terraform/envs/local/data/main.tf` descreve o `gsi4` só pelos incidentes.

## Arquivos

- **`run-core`**: novos: `DeliverRetainedMessages`, `ExpireRetainedMessages`, `AwaitedKey`, `RetainedMessage`, `RetainedMessages`; fixtures `CorrelationSamples`, `InMemoryMessageDestinations`, `InMemoryRetainedMessages`; testes `DeliverRetainedMessagesTest`, `ExpireRetainedMessagesTest`. Alterados: `PublishMessage`, `InterpreterEffect`, `MessageListener`, `MessageListening`, `MessageResult`, `MessageSubscription`, `MessageVerdict`, `ProcessRun`, `RunFact`, `RunMigrationAnalyzer`, `MessageDestinations`, `MessageWaits`; fixtures `FakeExpressionEngine`, `InMemoryRuns`; testes `PublishMessageTest`, `MessageListeningTest`, `ProcessRunMessagesTest`, `RunMigrationAnalyzerTest`.
- **`run-worker`**: novos: `LearnedKeys`, `MessageExpiryActivities`, `MessageExpiryCheck`, `MessageExpiryRound`, `MessageExpiryWorkflow`, `RetainedDeliveries`, `RetainedLookup`, `RetainedMessagesExpiration`, `MessageExpirySchedule`, `MessageExpirySettings`, `SystemSchedule`; testes `InterpreterWorkflowCorrelationTest`, `LearnedKeysTest`, `MessageExpiryCheckTest`, `RetainedDeliveriesTest`, `MessageExpiryScheduleTest`. Alterados: `README.md`, `application.properties`, `EffectView`, `EngineActivities`, `EngineWorker`, `InterpreterWorkflow`, `MessageExchange`, `MessageTranslation`, `MessageViews`, `RunActivities`, `RunActivityCalls`, `MessagePublicationRequestedRoute`, `MessageReport`, `MessageRequestedRoute`, `MessageSentRoute`, `ReconcilerSchedule`, `MigrationReconcileSchedule`, `UseCases`; testes `EngineActivitiesTest`, `EngineWorkerTest`, `FakeActivities`, `InterpreterWorkflowResumeTest`, `RecordedHistoriesReplayTest`, `WorkflowTracingReplayTest`, `MessageRoutesTest`.
- **`run` (API)**: alterados: `README.md`, `openapi.yaml`, `RunResponse`, `RunsResourceTest`.
- **`run-persistence`**: novos: `CorrelationEntries`, `DynamoRetainedMessages`; testes `CorrelationKeysPersistenceTest`, `DynamoRetainedMessagesTest`. Alterados: `README.md`, `DynamoMessageDestinations`, `DynamoMessageWaits`, `JsonText`, `MessageBodies`, `MessageSubscriptionItems`, `MigrationVerdicts`, `RunItem`, `RunParts`, `RunTable`; testes `DynamoMessageDestinationsTest`, `EventBodiesTest`, `MessageSubscriptionsPersistenceTest`.
- **`outbox`**: alterado: `MetricLines`.
- **`contracts`**: novos: exemplos `valid/with-retention.json` e `invalid/empty-retention.json` de `run.message-sent.v1`. Alterados: `README.md`, `run.message-sent.v1.json`, `check-contracts.spec.ts`.
- **`integration`**: alterado: `README.md`.
- **Terraform**: alterados: `grafana-dashboard-runs.json`, `observability_stack.tftest.hcl`.
- **`docs`**: alterados: ADRs 0019, 0029, 0040, 0043, 0048 e 0057, `observabilidade-de-recurso-novo.md`, `reprocessar-dlq-e-falhas-de-lote.md`.

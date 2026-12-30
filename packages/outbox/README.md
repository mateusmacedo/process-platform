# outbox

Lib Java compartilhada, no pacote `dev.processplatform.outbox`, com a outbox do [ADR 0032](../../docs/adr/0032-outbox-eventos-e-idempotencia.md) e o caminho de publicação do [ADR 0040](../../docs/adr/0040-topologia-de-mensagens-da-execucao.md): a forma do item da outbox, que as libs `board-persistence`, `run-persistence` e `task-persistence` gravam do mesmo jeito (o `access` grava com o mesmo `OutboxItem`, na própria aplicação), e o publicador e a varredura, que as aplicações `board-consumer`, `run-consumer`, `task-consumer` e `access-consumer` ligam. O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## O item da outbox

| Atributo                                                                                                                                     | Valor                                                                                   |
| -------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `pk` / `sk`                                                                                                                                  | `WS#<ws>#OUTBOX#<eventId>` / `EVENT`, fora da partição do agregado                      |
| `eventId`, `type`, `workspaceId`, `aggregateId`, `aggregateVersion`, `actor`, `correlationId`, `causationId`, `origin`, `occurredAt`, `body` | o envelope do ADR 0032; o corpo como o texto JSON do fato                               |
| `expiresAt`                                                                                                                                  | 7 dias, lido pelo TTL                                                                   |
| `gsi3pk` / `gsi3sk`                                                                                                                          | `WS#<ws>#OUTBOX` / `<gravadoEm>#<eventId>`, só enquanto a mensagem espera publicação    |
| `gsi5pk` / `gsi5sk`                                                                                                                          | `WS#<ws>#CHANGES` / `<instante do fato>#<eventId>`, em todo item                        |
| `resourceType`, `scopeBoardId`, `scopeCardId`, `scopeRunId`, `scopeTaskId`                                                                   | O recurso que o fato mudou e os ids que ele conhece (`ChangeLog.Entry`)                 |
| `rejectedAt`, `rejection`                                                                                                                    | só na mensagem que o esquema recusou: o instante e as palavras-chave e caminhos do erro |

O índice `gsi3` é esparso: guarda só a **mensagem** que espera publicação (`Messages`), que é o tipo com esquema em [`packages/contracts`](../contracts/README.md) ou um comando interno que a lib de persistência declara (no `run`, `run.cancel-requested.v1`, `run.pause-requested.v1` e `run.resume-requested.v1`). Os outros fatos ficam só na outbox, até o TTL ([ADR 0037](../../docs/adr/0037-modelo-de-dominio-do-board.md)), e servem às políticas do próprio serviço.

O índice `gsi5` é o registro de mudanças do workspace ([ADR 0045](../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)): o `OutboxItem.of` recebe, de cada lib de persistência, o tipo do recurso e o escopo do fato (`ChangeLog.Entry`) e grava as chaves em todo item, publicado ou não, sem escrita nova. O `ChangeLogReader` lê os itens depois de uma posição e antes de um instante, em ordem, até um limite, com o item a mais que diz se há mais, e pula o item vencido que o TTL ainda não apagou. O `ChangeFeed` põe sobre ele as regras da rota `changes` dos donos: o cursor opaco (o instante e o `eventId` em base64 url), a página de até 100 mudanças, a margem de 1 s e a retenção de 7 dias, com o cursor ilegível e o vencido recusados pelo erro do núcleo de quem lê (`ChangeFeed.Refusals`). Cada lib de persistência liga o `ChangeFeed` à porta `Changes` do seu núcleo, que fica só com a permissão de leitura.

## Publicador e varredura

- **`OutboxPublisher`**: confere a mensagem (o envelope com o corpo como objeto) contra o esquema do `type`, quando ele existe, faz o `PutEvents` no barramento de domínio (`EventBusName` = o ARN do SSM `events/domain-bus/arn`, `Source` = `dev.processplatform.<origin>`, `DetailType` = `type`, `Detail` = a mensagem) e marca o item como enviado, tirando o `gsi3pk` e o `gsi3sk` com a condição de eles ainda existirem. A mensagem que o esquema recusa, ou o item malformado, não vai para o barramento: sai do índice com `rejectedAt` e `rejection` e um log de erro. A falha do barramento ou da tabela sobe, para quem chamou tentar de novo; o consumidor descarta a repetição pelo `eventId`.
- **`OutboxSweep`**: lê o `gsi3` com `Scan` (a chave é por workspace) e republica, pelo mesmo publicador, o que foi gravado há mais de 2 minutos, até 100 itens por execução, um de cada vez.
- **Handlers**: `PublisherHandler` (`@Named("publisher")`), o lote do DynamoDB Streams, que publica cada item pendente inserido e para no primeiro registro que falha (`batchItemFailures`), e `SweepHandler` (`@Named("sweep")`), que roda a varredura e responde o resumo. O `OutboxProducers` monta o publicador e a varredura sobre o `DynamoDbAsyncClient` e o `EventBridgeAsyncClient` das extensões da aplicação e o `OutboxSettings` e o `Clock` da raiz de composição dela. A `sweep` abre um span por execução, `process sweep`, sem link.
- **Lote do stream** (`StreamBatch`, `StreamRecord` e `StreamChanges`, sem bean): o laço comum dos consumidores do DynamoDB Streams do `board`, do `run` e do `task`. Lê os registros, entrega cada um às `StreamChanges` da aplicação, para no primeiro que falha e responde `batchItemFailures`. Cada consumidor declara o próprio `StreamHandler` (`@Named("stream")`), que monta o `StreamBatch` com as `StreamChanges` dele.
- **Disputa de gravação** (`WriteDisputeLines`, sem bean): a linha e a medida `WriteDisputes` da gravação que se repetiu porque outro pedido a disputou, com as tentativas e se quem gravava desistiu. A lib de persistência de cada serviço leva até ela a disputa que o núcleo conta.

Os esquemas vêm de `packages/contracts/schemas`, copiados para o classpath da lib (`contracts/schemas/`) pelo `processResources`; o validador é o `com.networknt:json-schema-validator` 2.0.8, no dialeto 2020-12, com o `format` só como anotação ([ADR 0031](../../docs/adr/0031-contratos-entre-linguagens.md)).

## Log e medidas

- **`LogContext`**: as chaves de correlação no MDC, tiradas da rota (`ofRoute`) ou da mensagem (`ofMessage`), numa lista fechada: `workspaceId`, `operationId`, `cardId`, `runId`, `activationId`, `taskId`, `boardId`, `processId`, `incidentId`, `childRunId`, `partnerId`, `connectionId` e `suggestionId`. As oito últimas só entram quando a rota ou a mensagem traz o valor. O `during` troca as chaves da thread durante o trabalho e depois as devolve; o `adding` soma chaves às que já estão lá.
- **`MetricLines`**: a linha EMF de cada medida, com dois conjuntos de dimensões: `Service`, que soma as aplicações do serviço, e `Service` com `Application`, que as separa.

## Recibo e ações da transação

O `IdempotencyRecord` grava e lê os atributos do recibo da chave de idempotência (hash do pedido, desfecho, imagem e `expiresAt`), e o `TransactionActions`, as ações com condição (`putIfAbsent`, `putOverRevision`, `putIfAbsentOrExpired`) e a leitura da recusa (`refusedAt`, `disputed`). A chave do recibo, a leitura da imagem no agregado e a tradução da recusa no erro de cada núcleo ficam em cada lib de persistência.

## Uso

Nas libs de persistência, só o item e as ações da transação:

```groovy
dependencies {
  api project(':outbox')
}
```

Na aplicação de gatilhos não HTTP, que publica, a lib, a extensão do EventBridge e a ligação ao índice do Quarkus, porque a lib não tem `beans.xml` (assim a API, que recebe a lib pela lib de persistência, não descobre os handlers):

```groovy
dependencies {
  implementation project(':outbox')
  implementation 'io.quarkiverse.amazonservices:quarkus-amazon-eventbridge'
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

```properties
quarkus.index-dependency.outbox.group-id=dev.processplatform
quarkus.index-dependency.outbox.artifact-id=outbox
```

A raiz de composição produz o `OutboxSettings` (tabela, ARN do barramento e, no serviço que tem comandos internos, as mensagens que ele publica, para o span levar o nome delas) e o `Clock`; o `serverless.yml` declara as funções `publisher` (gatilho do stream da tabela) e `sweep` (`rate(1 minute)`), escolhidas por `QUARKUS_LAMBDA_HANDLER`. O SDK do EventBridge e a API de handler da Lambda entram na lib como `compileOnly`.

## Comandos

```bash
pnpm nx test outbox
pnpm nx spotlessCheck outbox
./gradlew :outbox:test -Pcoverage
```

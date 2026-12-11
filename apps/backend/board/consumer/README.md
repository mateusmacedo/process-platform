# board-consumer

Consumidor do DynamoDB Streams da tabela do serviço `board`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `board-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). Ela aplica as políticas assíncronas do quadro ([ADR 0037](../../../../docs/adr/0037-modelo-de-dominio-do-board.md)); hoje, "o pai acompanha os filhos" (`parentFollowsChildren`). Ela também publica a outbox da tabela no barramento de domínio ([ADR 0032](../../../../docs/adr/0032-outbox-eventos-e-idempotencia.md), [ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)), pelas funções `publisher` e `sweep` da lib [`outbox`](../../../../packages/outbox/README.md). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## A política "o pai acompanha os filhos"

- **Gatilho**: o fato `card.moved.v1` de um cartão que mudou de coluna e o `card.archived.v1` do cartão escolhido para arquivar (`with` nulo), lidos dos itens da outbox (`INSERT` de `WS#<ws>#OUTBOX#<eventId>` / `EVENT`). O descendente arquivado junto não aciona a política, porque o pai dele foi arquivado na mesma transação; o resto do stream passa sem efeito.
- **Regra** (`ParentFollowsChildren`, no `domain/model` do `board-core`): com a regra ligada e a coluna de conclusão escolhida, o pai que não está arquivado nem na conclusão vai para o fim dela quando a contagem dos filhos diretos por coluna, lida no pai pela chave, tem todos os filhos na conclusão (`children.total == children.in(doneColumn)`, com pelo menos um filho). O filho arquivado já saiu da contagem, então arquivar o último filho pendente também leva o pai.
- **Comando** (`FollowDoneChildren`, no `application/service` do `board-core`): o movimento do pai com `actor` `system`, o `correlationId` do fato e o `eventId` do fato como `Idempotency-Key` e como `causationId`, pelas mesmas barreiras e limites do movimento de uma pessoa (`CardMoving`, que o `MoveCard` também usa) e sem consulta ao `access`. O movimento do pai gera o próprio `card.moved.v1`, que aciona a política para o avô, e assim a reação sobe a hierarquia.
- **Recusa e repetição**: a recusa de uma barreira (`card_blocked`), de um limite (`column_wip_limit`), da coluna travada (`column_locked`) ou de dado que sumiu encerra a reação sem movimento, com um log, e o registro conta como processado; a disputa que passa das 3 tentativas (`conflict`) e a falha do DynamoDB devolvem o registro em `batchItemFailures`. O mesmo fato entregue de novo encontra o pai já na conclusão e não grava nada; duas entregas ao mesmo tempo, ou a entrega depois de uma pessoa tirar o pai da conclusão, esbarram no recibo da chave (`WS#<ws>#IDEMPOTENCY#system#<eventId>`, 24 h) e não movem o pai de novo.

## Publicador e varredura da outbox

- **`publisher`**: gatilho próprio no stream da tabela, ao lado do `stream` das políticas (relatório da 03, E11), para a falha de uma política não segurar a publicação. Cada item da outbox inserido que espera publicação (com as chaves do `gsi3`: o tipo com esquema em `packages/contracts`, como o `run.start-requested.v1`, o `card.created.v1` e o `card.moved.v1`) é conferido contra o esquema, publicado no barramento de domínio (`detail-type` = `type`, `detail` = o envelope com o corpo como objeto) e marcado como enviado, sem as chaves do `gsi3`. A mensagem que o esquema recusa não vai para o barramento: fica com `rejectedAt` e `rejection` e sai do índice, com um log de erro. Os fatos internos ficam só na outbox, para as políticas.
- **`sweep`**: agenda `rate(1 minute)`; lê o `gsi3` e republica, pelo mesmo publicador, o que foi gravado há mais de 2 minutos, até 100 itens por execução. A repetição que escapar é descartada pelo consumidor pelo `eventId` (ADR 0032).
- O handler de cada função vem da lib `outbox` (`@Named("publisher")` e `@Named("sweep")`), escolhido por `QUARKUS_LAMBDA_HANDLER`; a aplicação liga a lib ao índice do Quarkus (`quarkus.index-dependency.outbox.*`), produz o `OutboxSettings` (a tabela e o ARN do barramento, `DOMAIN_BUS_ARN`, do SSM `events/domain-bus/arn`) e traz o cliente do EventBridge pela extensão `quarkus-amazon-eventbridge`.

## Fila de entrada: a função `commands`

- **Gatilho** ([ADR 0040](../../../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)): a `board-inbox` (Terraform, `infra-local-data`, com a DLQ), que recebe do barramento de domínio o `card.milestone-requested.v1` e o `run.closed.v1` do `run` e o `task.decided.v1` do `task`. O corpo de cada mensagem é o evento do EventBridge: o tipo no `detail-type` e o envelope no `detail`.
- **Deduplicação**: cada mensagem vira um comando de política (`actor` `system`) com o `eventId` como chave de idempotência; o recibo, na mesma transação do efeito, descarta a mesma mensagem entregue de novo. Os fatos gravados levam o `eventId` como `causationId` e a correlação da mensagem.
- **Pedido de marco** (`ApplyMilestone`): leva o cartão para o fim da coluna que a versão do vínculo fixada na reserva liga ao marco e grava o `card.milestone-applied.v1` na mesma transação: `applied` (movido, ou já na coluna) ou `refused` com o código da regra (`column_removed`, `card_archived`, `column_locked`, `card_blocked`). O movimento é de `system`, não reativa o gatilho e entra acima do limite da coluna, rígido ou flexível, como o painel; a espera por vaga na coluna cheia é da entrega 05 (lacuna). Sem resposta, só com log: o cartão que não existe, a execução que não segura mais o cartão (já encerrada) e o marco que a versão fixada não conhece.
- **Encerramento** (`CloseCardRun`): libera a reserva só se o `runId` ainda for o do cartão, com o fato `card.run-released.v1` no histórico; com a regra `processEndMovesCard` e a execução concluída (`cause` `completed`, qualquer desfecho), leva o cartão para a coluna de conclusão na mesma transação, pelas barreiras e limites; a recusa do movimento não segura a liberação. Em seguida, para a mesma mensagem, `ReleaseDelegatedSteps` desfaz o elo dos filhos do cartão dono (pelo índice dos filhos) que ainda executam uma etapa daquela execução, um filho por transação, com o fato `card.step-ended.v1` (a tarefa, a execução e a causa) no histórico do filho; o filho delegado que uma pessoa pôs sob outro pai não é achado.
- **Decisão de tarefa** (`FinishDelegatedCard`): o cartão filho que executa a etapa delegada (achado pelo índice da tarefa) perde o elo com ela em toda decisão (fato `card.step-released.v1`); concluir ou escolher o leva também para a coluna de conclusão, na mesma transação, pelas barreiras e limites. Acionar exceção, o movimento recusado e o filho que já está na conclusão gravam só o elo desfeito.
- **Falhas**: cada mensagem é aplicada sozinha, com prazo de 10 s, e a resposta lista em `batchItemFailures` só as que falharam (erro do DynamoDB, disputa que passou das tentativas, prazo, corpo fora do formato ou tipo que o `board` não consome); o SQS as entrega de novo e, depois de 5 recebimentos, as leva para a DLQ da `board-inbox`. A recusa de uma regra do quadro é o resultado da mensagem, e não falha.

## Estrutura

Pacotes da rule `services-java` de `apps/backend` (`dev.playground.board.consumer`):

- `adapters/in/stream/`: o `StreamHandler` (o handler de lote da Lambda, escolhido por `QUARKUS_LAMBDA_HANDLER=stream`, que lê o evento com o Jackson e para no primeiro registro que falha), o `ChangeRecord` (um registro do stream), a porta `Changes` e o `OutboxFacts`, que traduz o fato da outbox no comando da política.
- `adapters/in/queue/`: o `CommandsHandler` (o handler de lote do SQS, escolhido por `QUARKUS_LAMBDA_HANDLER=commands`), a `InboxMessage` (o evento do barramento lido do corpo da mensagem) e a `InboxCommands` (cada tipo no caso de uso dele).
- `config/`: a configuração (`ConsumerConfig`, com o nome da tabela e o ARN do barramento) e a raiz de composição (`UseCases`), que monta o `FollowDoneChildren`, o `ApplyMilestone`, o `CloseCardRun` e o `FinishDelegatedCard` sobre os adaptadores da lib `board-persistence`, os mesmos da API, e produz o `OutboxSettings` do publicador e da varredura.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`: uma linha por lote (`records`, `failedAt`), uma por movimento ou recusa da política e uma, com o erro, por registro que falha. A função `commands` escreve uma linha por lote (`messages`, `failed`) e uma por mensagem, com o `messageId`, o `eventId`, o tipo e o resultado (`APPLIED`, `REFUSED` com o código, ou `IGNORED` com o motivo), ou com o erro.

## Gatilho e recursos

| O quê                                                                                                                                    | Dono                                                                                                                |
| ---------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Tabela e stream (`board/table/{name,arn,stream-arn}`)                                                                                    | Terraform (`infra-local-data`)                                                                                      |
| Funções `stream`, `publisher`, `sweep` e `commands`, os dois gatilhos do stream, a regra agendada, o gatilho da fila de entrada e a role | este `serverless.yml`                                                                                               |
| Barramento de domínio (`events/domain-bus/arn`)                                                                                          | Terraform (`infra-local-data`)                                                                                      |
| Fila de falhas (`board-consumer-<stage>-failed-batches`)                                                                                 | este `serverless.yml`; guarda só a posição dos lotes que esgotaram as tentativas (os fatos ficam na outbox, 7 dias) |
| Fila de entrada e DLQ (`board/inbox-queue/{url,arn}`, `board/inbox-dlq/{url,arn}`)                                                       | Terraform (`infra-local-data`); a função `commands` só lê o ARN da fila no SSM                                      |

O gatilho começa em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`; a função tem 60 s e cada registro, até 20 s. A role lê o stream, manda para a fila de falhas e, na tabela, tem só `GetItem`, `Query` (tabela e índices), `PutItem` e `ConditionCheckItem`, o que o movimento lê e grava, mais o que a outbox pede: `UpdateItem` na tabela (a marcação do envio), `Scan` só no índice `gsi3` (a chave dele é por workspace) e `events:PutEvents` só no ARN do barramento de domínio. O `publisher` tem o mesmo lote, as mesmas tentativas e a mesma fila de falhas do `stream`.

## Comandos

```bash
pnpm nx test board-consumer
pnpm nx spotlessCheck board-consumer
pnpm nx build board-consumer      # zip JVM, para o Floci
pnpm nx deploy board-consumer     # deploy no Floci, depois do Terraform da tabela
pnpm nx remove board-consumer     # tira a função, o gatilho e a fila de falhas
pnpm nx flociTest board-consumer  # a política contra a tabela e o stream do Floci
```

O `flociTest` roda só os testes com a tag `floci`. O `FlociPublisherTest` ativa um vínculo e move um cartão para a coluna de gatilho pelos comandos do núcleo, na tabela do Floci, entrega ao handler `publisher` os registros lidos do stream e acha o `run.start-requested.v1` na fila `playground-local-run-inbox` (URL no SSM `run/inbox-queue/url`); num segundo movimento, sem o `publisher`, confere que o item continua pendente e que a varredura (`sweep`, com o relógio além do prazo) o envia. O `FlociFollowChildrenTest` é um JUnit sem `@QuarkusTest`, como o `FlociPublisherTest`, porque o consumidor só tem o runtime da Lambda: ele grava pelos comandos do núcleo na tabela `playground-local-board` do Floci, num workspace novo por teste, apagado no fim, lê os registros do stream pelo SDK e os entrega ao handler montado como na aplicação: o pai vai para a conclusão depois do último filho, o mesmo registro entregue de novo não o move outra vez, nem depois de uma pessoa tirá-lo de lá, e o pai fica enquanto há filho pendente. Os dois ficam fora do CI, como o do `board`.

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :board-consumer:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 :board-consumer:quarkusBuild
```

# board-consumer

Consumidor do DynamoDB Streams da tabela do serviço `board`, em Java 21 com Quarkus: uma aplicação separada da API, só com a extensão `quarkus-amazon-lambda` e sobre o núcleo `board-core` ([ADR 0008](../../../../docs/adr/0008-adapters-de-runtime.md)). Ela aplica as políticas assíncronas do quadro ([ADR 0037](../../../../docs/adr/0037-modelo-de-dominio-do-board.md)); hoje, "o pai acompanha os filhos" (`parentFollowsChildren`). O publicador da outbox ([ADR 0032](../../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)) entra aqui quando o barramento de eventos existir. O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## A política "o pai acompanha os filhos"

- **Gatilho**: o fato `card.moved.v1` de um cartão que mudou de coluna e o `card.archived.v1` do cartão escolhido para arquivar (`with` nulo), lidos dos itens da outbox (`INSERT` de `WS#<ws>#OUTBOX#<eventId>` / `EVENT`). O descendente arquivado junto não aciona a política, porque o pai dele foi arquivado na mesma transação; o resto do stream passa sem efeito.
- **Regra** (`ParentFollowsChildren`, no `domain/model` do `board-core`): com a regra ligada e a coluna de conclusão escolhida, o pai que não está arquivado nem na conclusão vai para o fim dela quando a contagem dos filhos diretos por coluna, lida no pai pela chave, tem todos os filhos na conclusão (`children.total == children.in(doneColumn)`, com pelo menos um filho). O filho arquivado já saiu da contagem, então arquivar o último filho pendente também leva o pai.
- **Comando** (`FollowDoneChildren`, no `application/service` do `board-core`): o movimento do pai com `actor` `system`, o `correlationId` do fato e o `eventId` do fato como `Idempotency-Key` e como `causationId`, pelas mesmas barreiras e limites do movimento de uma pessoa (`CardMoving`, que o `MoveCard` também usa) e sem consulta ao `access`. O movimento do pai gera o próprio `card.moved.v1`, que aciona a política para o avô, e assim a reação sobe a hierarquia.
- **Recusa e repetição**: a recusa de uma barreira (`card_blocked`), de um limite (`column_wip_limit`), da coluna travada (`column_locked`) ou de dado que sumiu encerra a reação sem movimento, com um log, e o registro conta como processado; a disputa que passa das 3 tentativas (`conflict`) e a falha do DynamoDB devolvem o registro em `batchItemFailures`. O mesmo fato entregue de novo encontra o pai já na conclusão e não grava nada; duas entregas ao mesmo tempo, ou a entrega depois de uma pessoa tirar o pai da conclusão, esbarram no recibo da chave (`WS#<ws>#IDEMPOTENCY#system#<eventId>`, 24 h) e não movem o pai de novo.

## Estrutura

Pacotes da rule `services-java` de `apps/backend` (`dev.playground.board.consumer`):

- `adapters/in/stream/`: o `StreamHandler` (o handler de lote da Lambda, escolhido por `QUARKUS_LAMBDA_HANDLER=stream`, que lê o evento com o Jackson e para no primeiro registro que falha), o `ChangeRecord` (um registro do stream), a porta `Changes` e o `OutboxFacts`, que traduz o fato da outbox no comando da política.
- `config/`: a configuração (`ConsumerConfig`, com o nome da tabela) e a raiz de composição (`UseCases`), que monta o `FollowDoneChildren` sobre os adaptadores da lib `board-persistence`, os mesmos da API.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`: uma linha por lote (`records`, `failedAt`), uma por movimento ou recusa da política e uma, com o erro, por registro que falha.

## Gatilho e recursos

| O quê                                                    | Dono                                                                                                                |
| -------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| Tabela e stream (`board/table/{name,arn,stream-arn}`)    | Terraform (`infra-local-data`)                                                                                      |
| Função `stream`, gatilho do stream e role                | este `serverless.yml`                                                                                               |
| Fila de falhas (`board-consumer-<stage>-failed-batches`) | este `serverless.yml`; guarda só a posição dos lotes que esgotaram as tentativas (os fatos ficam na outbox, 7 dias) |

O gatilho começa em `LATEST`, com lotes de até 100 registros, até 5 tentativas, divisão do lote que derruba a função e `ReportBatchItemFailures`; a função tem 60 s e cada registro, até 20 s. A role lê o stream, manda para a fila de falhas e, na tabela, tem só `GetItem`, `Query` (tabela e índices), `PutItem` e `ConditionCheckItem`, o que o movimento lê e grava.

## Comandos

```bash
pnpm nx test board-consumer
pnpm nx spotlessCheck board-consumer
pnpm nx build board-consumer      # zip JVM, para o Floci
pnpm nx deploy board-consumer     # deploy no Floci, depois do Terraform da tabela
pnpm nx remove board-consumer     # tira a função, o gatilho e a fila de falhas
pnpm nx flociTest board-consumer  # a política contra a tabela e o stream do Floci
```

O `flociTest` roda só os testes com a tag `floci` (`FlociFollowChildrenTest`): um JUnit sem `@QuarkusTest`, porque o consumidor só tem o runtime da Lambda, que grava pelos comandos do núcleo na tabela `playground-local-board` do Floci, num workspace novo por teste, apagado no fim, lê os registros do stream pelo SDK e os entrega ao handler montado como na aplicação: o pai vai para a conclusão depois do último filho, o mesmo registro entregue de novo não o move outra vez, nem depois de uma pessoa tirá-lo de lá, e o pai fica enquanto há filho pendente. Fica fora do CI, como o do `board`.

## Dependências

O projeto tem o próprio lock (`gradle.lockfile`). Depois de mudar uma dependência:

```bash
./gradlew :board-consumer:resolveAndLockAll --write-locks
./gradlew --write-verification-metadata sha256 :board-consumer:quarkusBuild
```
